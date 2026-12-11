package com.carsale.erp.shared.document.document;

import com.carsale.erp.importpipeline.util.AuctionParseResult;
import com.carsale.erp.shared.document.DocumentParser;
import com.carsale.erp.shared.dto.SaleProgress;
import com.carsale.erp.shared.ocr.DocumentAiClient;
import com.carsale.erp.shared.regex.RegexConstants;
import com.carsale.erp.shared.utils.Utils;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Extracts fields from a port Charge Advice document using the Document AI
 * {@code charge_advice} custom extractor processor.
 */
@Component
public class ChargeAdvice implements DocumentParser {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Map<String, String> TYPE_TO_FIELD = new LinkedHashMap<>();
    private static final Map<String, String> INVOICE_CHILD_TO_KEY = new LinkedHashMap<>();

    static {
        TYPE_TO_FIELD.put("reference_no", "chargeAdviceReferenceNo");
        TYPE_TO_FIELD.put("issue_date", "chargeAdviceIssueDate");
        TYPE_TO_FIELD.put("customer_name", "chargeAdviceCustomerName");
        TYPE_TO_FIELD.put("generated_by", "chargeAdviceGeneratedBy");
        TYPE_TO_FIELD.put("vessel_name", "chargeAdviceVesselName");
        TYPE_TO_FIELD.put("in_bound_voyage", "chargeAdviceInBoundVoyage");
        TYPE_TO_FIELD.put("out_bound_voyage", "chargeAdviceOutBoundVoyage");

        TYPE_TO_FIELD.put("chassis_no", "chargeAdviceChassisNo");
        TYPE_TO_FIELD.put("vessel_name_voyage", "chargeAdviceVesselNameVoyage");
        TYPE_TO_FIELD.put("date_of_discharge", "chargeAdviceDateOfDischarge");
        TYPE_TO_FIELD.put("date_of_delivery", "chargeAdviceDateOfDelivery");
        TYPE_TO_FIELD.put("mt_or_cbm", "chargeAdviceMtOrCbm");

        TYPE_TO_FIELD.put("total_amount_usd", "chargeAdviceTotalAmountUsd");
        TYPE_TO_FIELD.put("total_amount_slr", "chargeAdviceTotalAmountSlr");
        TYPE_TO_FIELD.put("total_tax_slr", "chargeAdviceTotalTaxSlr");
        TYPE_TO_FIELD.put("total_invoice_slr", "chargeAdviceTotalInvoiceSlr");
        TYPE_TO_FIELD.put("conversion_rate", "chargeAdviceConversionRate");
        TYPE_TO_FIELD.put("conversion_date", "chargeAdviceConversionDate");

        INVOICE_CHILD_TO_KEY.put("tariff", "tariff");
        INVOICE_CHILD_TO_KEY.put("description", "description");
        INVOICE_CHILD_TO_KEY.put("qty", "qty");
        INVOICE_CHILD_TO_KEY.put("tariff_rate", "tariffRate");
        INVOICE_CHILD_TO_KEY.put("amount_usd", "amountUsd");
    }

    private final String processorId;

    public ChargeAdvice(@Value("${app.ocr.documentAi.chargeAdviceProcessorId:}") String processorId) {
        this.processorId = processorId == null ? "" : processorId.trim();
    }

    @Override
    public AuctionParseResult parsePage(String text) {
        return null;
    }

    @Override
    public AuctionParseResult parsePage(DocumentAiClient.DocumentAiResult documentAi) {
        AuctionParseResult result = AuctionParseResult.builder().build();
        if (documentAi == null) {
            result.setSuccess(false);
            result.setMessage("Document AI returned no result.");
            return result;
        }
        result.setRawText(documentAi.getText());

        List<Map<String, String>> invoiceLines = new ArrayList<>();
        Map<String, String> currentLine = null;

        List<SaleProgress.DocumentAiEntity> entities = documentAi.getEntities();
        if (entities != null) {
            for (SaleProgress.DocumentAiEntity entity : entities) {
                if (entity == null || entity.getType() == null) {
                    continue;
                }
                String normalizedType = normalizeType(entity.getType());
                if ("invoice_details".equals(normalizedType)) {
                    if (currentLine != null && !currentLine.isEmpty()) {
                        invoiceLines.add(currentLine);
                    }
                    currentLine = new LinkedHashMap<>();
                    continue;
                }
                if ("chassis_details".equals(normalizedType)) {
                    continue;
                }

                String invoiceKey = INVOICE_CHILD_TO_KEY.get(normalizedType);
                if (invoiceKey != null) {
                    String cleaned = cleanInvoiceValue(invoiceKey, entity.getValue());
                    if (cleaned != null) {
                        if (currentLine == null || currentLine.containsKey(invoiceKey)) {
                            if (currentLine != null && !currentLine.isEmpty()) {
                                invoiceLines.add(currentLine);
                            }
                            currentLine = new LinkedHashMap<>();
                        }
                        currentLine.put(invoiceKey, cleaned);
                    }
                    continue;
                }

                String field = Utils.mapDocumentTypeToField(entity.getType(), TYPE_TO_FIELD);
                if (field == null) {
                    continue;
                }
                String cleaned = cleanValue(field, entity.getValue());
                if (cleaned != null && !result.getFields().containsKey(field)) {
                    result.put(field, cleaned);
                }
            }
        }

        if (currentLine != null && !currentLine.isEmpty()) {
            invoiceLines.add(currentLine);
        }
        if (!invoiceLines.isEmpty()) {
            try {
                result.put("chargeAdviceInvoiceDetailsJson", OBJECT_MAPPER.writeValueAsString(invoiceLines));
            } catch (Exception ignored) {
                // ignore serialization failure
            }
        }

        Utils.finish(result, "Document AI (charge advice)");
        return result;
    }

    @Override
    public String getProcessorId() {
        return this.processorId;
    }

    @Override
    public String getDocumentName() {
        return "charge advice";
    }

    @Override
    public String getOcrLanguage() {
        return "";
    }

    private static String normalizeType(String type) {
        if (type == null) {
            return "";
        }
        return type.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
    }

    public static String cleanValue(String field, String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().replaceAll(RegexConstants.Text.WHITESPACE, " ");
        value = value.replaceAll(RegexConstants.Text.LEADING_PUNCT, "")
                .replaceAll(RegexConstants.Text.TRAILING_PUNCT, "")
                .trim();
        if (value.isEmpty()) {
            return null;
        }
        if ("chargeAdviceTotalAmountUsd".equals(field)
                || "chargeAdviceTotalAmountSlr".equals(field)
                || "chargeAdviceTotalTaxSlr".equals(field)
                || "chargeAdviceTotalInvoiceSlr".equals(field)
                || "chargeAdviceConversionRate".equals(field)
                || "chargeAdviceMtOrCbm".equals(field)) {
            return cleanNumeric(value);
        }
        return value;
    }

    private static String cleanInvoiceValue(String key, String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().replaceAll(RegexConstants.Text.WHITESPACE, " ");
        if (value.isEmpty()) {
            return null;
        }
        if ("qty".equals(key) || "tariffRate".equals(key) || "amountUsd".equals(key)) {
            return cleanNumeric(value);
        }
        return value;
    }

    private static String cleanNumeric(String value) {
        String stripped = value.replaceAll("\\((?:USD|SLR|LKR)\\)", "")
                .replaceAll("(?i)\\b(?:USD|SLR|LKR)\\b", "")
                .trim();
        return stripped.isEmpty() ? value : stripped;
    }
}
