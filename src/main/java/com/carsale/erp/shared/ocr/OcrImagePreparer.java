package com.carsale.erp.shared.ocr;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Iterator;
import java.util.Map;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

import com.carsale.erp.importpipeline.util.AuctionParseResult;
import com.carsale.erp.shared.document.DocumentParser;
import com.carsale.erp.shared.utils.Utils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
@Slf4j
public class OcrImagePreparer {

    private final int maxImageSide;
    //private final int pdfRenderDpi;
    private final OcrClientRouter ocrClients;
    private final DocumentAiClient documentAiClient;
    private final AuctionSheetImagePreparer auctionSheetImagePreparer;
    private final String language;

    public OcrImagePreparer(
            OcrClientRouter ocrClients,
            @Value("${app.ocr.ocrspace.maxImageSide:2200}") int maxImageSide,
            @Value("${app.ocr.clearance.language:eng}") String language,
            DocumentAiClient documentAiClient,
            AuctionSheetImagePreparer auctionSheetImagePreparer
    ) {
        this.ocrClients = ocrClients;
        this.maxImageSide = maxImageSide > 0 ? maxImageSide : 2200;
        this.language = language == null || language.trim().isEmpty() ? "eng" : language.trim();
        this.documentAiClient = documentAiClient;
        this.auctionSheetImagePreparer = auctionSheetImagePreparer;
    }

    public AuctionParseResult parsePage(MultipartFile file, DocumentParser documentParser, String provider) {
        return parsePage(file, documentParser, provider, resolveLanguage(documentParser));
    }

    public String extractText(MultipartFile file, String provider) {
        if (file == null || file.isEmpty()) {
            return "";
        }
        File temp = null;
        try {
            temp = File.createTempFile("detect-type-", Utils.suffix(file.getOriginalFilename()));
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, temp.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            OcrClient client = ocrClients.clientFor(provider);
            BufferedImage image = ImageIO.read(temp);
            if (image == null) {
                return "";
            }
            File imageTemp = writeUploadImage(prepare(image), client);
            try {
                long ocrStart = System.currentTimeMillis();
                String text = client.recognize(imageTemp, language);
                log.info("[TIMING] detectType OCR ({}): {}ms", provider, System.currentTimeMillis() - ocrStart);
                return text == null ? "" : text;
            } finally {
                tryDelete(imageTemp);
            }
        } catch (Throwable ex) {
            log.warn("Document type OCR check failed: {}", ex.toString());
            return "";
        } finally {
            tryDelete(temp);
        }
    }

    public AuctionParseResult parsePage(MultipartFile file, DocumentParser documentParser, String provider, String language) {
        AuctionParseResult failed = AuctionParseResult.builder().build();
        String documentName = documentParser.getDocumentName();
        if (file == null || file.isEmpty()) {
            failed.setSuccess(false);
            failed.setMessage("Please upload " + documentName + ".");
            return failed;
        }
        File temp = null;
        long startMs = System.currentTimeMillis();
        try {
            String prefix = Utils.toSlug(documentName);
            temp = File.createTempFile(prefix, Utils.suffix(file.getOriginalFilename()));
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, temp.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            long copyMs = System.currentTimeMillis() - startMs;
            String ocrLanguage = (language == null || language.trim().isEmpty())
                    ? resolveLanguage(documentParser)
                    : language.trim();
            AuctionParseResult parsed = readDocumentText(
                    temp, file.getOriginalFilename(), ocrLanguage, provider, documentParser);
            log.info("[TIMING] parsePage({}) total={}ms (copyTemp={}ms, success={}, fields={})",
                    documentName, System.currentTimeMillis() - startMs, copyMs,
                    parsed != null && parsed.isSuccess(),
                    parsed != null && parsed.getFields() != null ? parsed.getFields().size() : 0);
            log.info("OCR text:\n{}", parsed.getRawText());
            return parsed;
        } catch (Throwable ex) {
            log.error("OCR failed", ex);
            failed.setSuccess(false);
            String detail = ex.getMessage();
            if (OcrClient.isUserFacingError(detail)) {
                failed.setMessage(detail + " You can fill the form manually.");
            } else {
                failed.setMessage("Could not read page. You can fill the form manually.");
            }
            return failed;
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp.toPath());
                } catch (IOException ignored) {
                }
            }
        }
    }

    private String resolveLanguage(DocumentParser parser) {
        if (parser != null) {
            String fromParser = parser.getOcrLanguage();
            if (fromParser != null && !fromParser.trim().isEmpty()) {
                return fromParser.trim();
            }
        }
        return language;
    }

    public AuctionParseResult readDocumentText(File file, String originalName, String language, String provider, DocumentParser parser) throws Exception {
        File prepared = null;
        File working = file;
        String workingName = originalName;
        try {
            if (isAuctionSheet(parser)) {
                prepared = auctionSheetImagePreparer.prepare(file);
                if (prepared != null) {
                    working = prepared;
                    workingName = jpegName(originalName);
                }
            }
            AuctionParseResult documentAiResult = tryDocumentAi(working, workingName, parser);
            if (documentAiResult != null && documentAiResult.isSuccess() && !auctionNeedsAnotherRead(parser, documentAiResult)) {
                return documentAiResult;
            }
            AuctionParseResult ocrResult = null;
            try {
                ocrResult = readWithOcr(working, language, provider, parser);
            } catch (Exception ex) {
                if (documentAiResult == null || !documentAiResult.isSuccess()) {
                    throw ex;
                }
                log.warn("OCR fallback failed for {}: {}", parser.getDocumentName(), ex.toString());
            }
            if (documentAiResult != null && documentAiResult.isSuccess()) {
                fillAuctionGaps(documentAiResult, ocrResult);
                return documentAiResult;
            }
            if (ocrResult != null && ocrResult.isSuccess()) {
                return ocrResult;
            }
            return documentAiResult != null ? documentAiResult : ocrResult;
        } finally {
            if (prepared != null) {
                tryDelete(prepared);
            }
        }
    }

    private static boolean isAuctionSheet(DocumentParser parser) {
        return parser != null && DocumentAiConstants.Documents.AUCTION_SHEET.equals(parser.getDocumentName());
    }

    private static String jpegName(String originalName) {
        if (originalName == null || originalName.trim().isEmpty()) {
            return "auction-sheet.jpg";
        }
        int dot = originalName.lastIndexOf('.');
        String base = dot > 0 ? originalName.substring(0, dot) : originalName;
        return base + ".jpg";
    }

    private AuctionParseResult readWithOcr(File working, String language, String provider, DocumentParser parser) throws Exception {
        OcrClient client = ocrClients.clientFor(provider);
        BufferedImage image = ImageIO.read(working);
        if (image == null) {
            throw new IOException("Unsupported image format.");
        }
        File imageTemp = writeUploadImage(isAuctionSheet(parser) ? image : prepare(image), client);
        try {
            return parser.parsePage(client.recognize(imageTemp, language));
        } finally {
            tryDelete(imageTemp);
        }
    }

    private static boolean auctionNeedsAnotherRead(DocumentParser parser, AuctionParseResult result) {
        if (!isAuctionSheet(parser) || result == null || result.getFields() == null) {
            return false;
        }
        return blankField(result, "mileage")
                || blankField(result, "year")
                || blankField(result, "fuel")
                || blankField(result, "modelCode")
                || blankField(result, "colorCode");
    }

    private static boolean blankField(AuctionParseResult result, String key) {
        String value = result.getFields().get(key);
        return value == null || value.trim().isEmpty();
    }

    private static void fillAuctionGaps(AuctionParseResult target, AuctionParseResult extra) {
        if (target == null || extra == null || extra.getFields() == null) {
            return;
        }
        if (target.getFields() == null) {
            target.setFields(new java.util.LinkedHashMap<String, String>());
        }
        for (Map.Entry<String, String> entry : extra.getFields().entrySet()) {
            if (blankField(target, entry.getKey()) && entry.getValue() != null && !entry.getValue().trim().isEmpty()) {
                target.getFields().put(entry.getKey(), entry.getValue().trim());
            }
        }
    }

    private AuctionParseResult tryDocumentAi(File file, String originalName, DocumentParser parser) {
        if (parser == null) {
            return null;
        }
        String processorId = parser.getProcessorId();
        if (processorId == null || processorId.trim().isEmpty()) {
            return null;
        }
        try {
            DocumentAiClient.DocumentAiResult documentAi = documentAiClient.process(file, originalName, parser);
            if (documentAi == null) {
                return null;
            }
            return parser.parsePage(documentAi);
        } catch (Exception ex) {
            log.warn("Document AI failed for {}: {}", parser.getDocumentName(), ex.toString());
            return null;
        }
    }

    private BufferedImage prepare(BufferedImage source) {
        BufferedImage rgb = toRgb(source);
        int width = rgb.getWidth();
        int height = rgb.getHeight();
        double scale = 1.0d;
        if (width > maxImageSide || height > maxImageSide) {
            scale = Math.min((double) maxImageSide / width, (double) maxImageSide / height);
        }
        int targetWidth = Math.max(1, (int) Math.round(width * scale));
        int targetHeight = Math.max(1, (int) Math.round(height * scale));

        BufferedImage scaled = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, targetWidth, targetHeight);
        graphics.drawImage(rgb, 0, 0, targetWidth, targetHeight, null);
        graphics.dispose();
        return enhanceHandwriting(scaled);
    }

    private BufferedImage enhanceHandwriting(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        BufferedImage enhanced = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int rgb = source.getRGB(x, y);
                int gray = ((((rgb >> 16) & 0xff) * 30) + (((rgb >> 8) & 0xff) * 59) + ((rgb & 0xff) * 11)) / 100;
                int value = (int) ((gray - 128) * 1.35d + 128);
                if (value < 0) {
                    value = 0;
                } else if (value > 255) {
                    value = 255;
                }
                if (value < 48) {
                    value = 0;
                } else if (value > 232) {
                    value = 255;
                }
                enhanced.setRGB(x, y, (value << 16) | (value << 8) | value);
            }
        }
        return enhanced;
    }

    private File writeUploadImage(BufferedImage source, OcrClient client) throws IOException {
        BufferedImage image = toRgb(source);
        File temp = File.createTempFile("doc-", ".jpg");
        float quality = 0.88f;
        double scale = 1.0d;

        for (int attempt = 0; attempt < 14; attempt++) {
            BufferedImage scaled = scaleImage(image, scale);
            writeJpeg(scaled, temp, quality);
            if (temp.length() <= client.maxUploadBytes()) {
                return temp;
            }
            if (quality > 0.45f) {
                quality -= 0.1f;
            } else {
                scale *= 0.85d;
                quality = 0.85f;
            }
        }

        throw new IOException(
                "Could not compress the document below the " + client.displayName()
                        + " size limit (" + formatMb(client.maxUploadBytes()) + ")."
        );
    }

    private BufferedImage scaleImage(BufferedImage source, double scale) {
        if (scale >= 0.999d) {
            return source;
        }
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, width, height);
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();
        return scaled;
    }

    private BufferedImage toRgb(BufferedImage source) {
        if (source.getType() == BufferedImage.TYPE_INT_RGB) {
            return source;
        }
        BufferedImage rgb = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = rgb.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
        graphics.drawImage(source, 0, 0, null);
        graphics.dispose();
        return rgb;
    }

    private void writeJpeg(BufferedImage image, File file, float quality) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IOException("No JPEG writer available.");
        }
        ImageWriter writer = writers.next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        if (param.canWriteCompressed()) {
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
        }
        try (ImageOutputStream output = ImageIO.createImageOutputStream(file)) {
            writer.setOutput(output);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
    }

    private void tryDelete(File file) {
        if (file == null) {
            return;
        }
        try {
            java.nio.file.Files.deleteIfExists(file.toPath());
        } catch (IOException ignored) {
        }
    }

    private static String formatMb(long bytes) {
        double mb = bytes / 1000000.0d;
        if (mb == Math.rint(mb)) {
            return (long) mb + " MB";
        }
        return String.format("%.1f MB", mb);
    }
}
