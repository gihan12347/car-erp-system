package com.carsale.erp.shared.vehicle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class VehicleSummary {

    private final Vehicle vehicle;
    private final String title;
    private final String stageLabel;
    private final String stockNo;
    private final int onFileCount;
    private final int pendingCount;
    private final int skippedCount;
    private final int progressPercent;
    private final String totalCost;
    private final String askingPrice;
    private final String actualPrice;
    private final boolean pricesEditable;
    private final List<SpecLine> highlights;
    private final List<SpecLine> specs;
    private final List<PhotoCard> photos;
    private final List<DocumentCard> documents;
    private final List<PriceGroup> priceGroups;
    private final List<ShareFeatureGroup> shareFeatureGroups;
    private final List<String> notes;
    private final PlaceCard yard;
    private final PlaceCard sale;

    public VehicleSummary(
            Vehicle vehicle,
            String title,
            String stageLabel,
            String stockNo,
            int onFileCount,
            int pendingCount,
            int skippedCount,
            int progressPercent,
            String totalCost,
            String askingPrice,
            String actualPrice,
            boolean pricesEditable,
            List<SpecLine> highlights,
            List<SpecLine> specs,
            List<PhotoCard> photos,
            List<DocumentCard> documents,
            List<PriceGroup> priceGroups,
            List<ShareFeatureGroup> shareFeatureGroups,
            List<String> notes,
            PlaceCard yard,
            PlaceCard sale
    ) {
        this.vehicle = vehicle;
        this.title = title;
        this.stageLabel = stageLabel;
        this.stockNo = stockNo;
        this.onFileCount = onFileCount;
        this.pendingCount = pendingCount;
        this.skippedCount = skippedCount;
        this.progressPercent = progressPercent;
        this.totalCost = totalCost;
        this.askingPrice = askingPrice;
        this.actualPrice = actualPrice;
        this.pricesEditable = pricesEditable;
        this.highlights = highlights;
        this.specs = specs;
        this.photos = photos;
        this.documents = documents;
        this.priceGroups = priceGroups;
        this.shareFeatureGroups = shareFeatureGroups == null
                ? Collections.<ShareFeatureGroup>emptyList()
                : shareFeatureGroups;
        this.notes = notes;
        this.yard = yard;
        this.sale = sale;
    }

    public Vehicle getVehicle() {
        return vehicle;
    }

    public String getTitle() {
        return title;
    }

    public String getStageLabel() {
        return stageLabel;
    }

    public String getStockNo() {
        return stockNo;
    }

    public int getOnFileCount() {
        return onFileCount;
    }

    public int getPendingCount() {
        return pendingCount;
    }

    public int getSkippedCount() {
        return skippedCount;
    }

    public int getTrackedCount() {
        return onFileCount + pendingCount;
    }

    public int getProgressPercent() {
        return progressPercent;
    }

    public String getTotalCost() {
        return totalCost;
    }

    public String getAskingPrice() {
        return askingPrice;
    }

    public String getActualPrice() {
        return actualPrice;
    }

    public boolean isPricesEditable() {
        return pricesEditable;
    }

    public List<SpecLine> getHighlights() {
        return highlights;
    }

    public List<SpecLine> getSpecs() {
        return specs;
    }

    public List<PhotoCard> getPhotos() {
        return photos;
    }

    public List<DocumentCard> getDocuments() {
        return documents;
    }

    public List<PriceGroup> getPriceGroups() {
        return priceGroups;
    }

    public List<ShareFeatureGroup> getShareFeatureGroups() {
        return shareFeatureGroups;
    }

    public boolean isShareFeaturesEmpty() {
        return shareFeatureGroups.isEmpty();
    }

    public List<String> getNotes() {
        return notes;
    }

    public PlaceCard getYard() {
        return yard;
    }

    public PlaceCard getSale() {
        return sale;
    }

    public List<PlaceCard> getPlaces() {
        return Arrays.asList(yard, sale);
    }

    public boolean isPricesEmpty() {
        return priceGroups.isEmpty();
    }

    public static final class SpecLine {
        private final String label;
        private final String value;
        private final boolean total;

        public SpecLine(String label, String value) {
            this(label, value, false);
        }

        public SpecLine(String label, String value, boolean total) {
            this.label = label;
            this.value = value;
            this.total = total;
        }

        public String getLabel() {
            return label;
        }

        public String getValue() {
            return value;
        }

        public boolean isTotal() {
            return total;
        }
    }

    public static final class PhotoCard {
        private final String url;
        private final String name;
        private final boolean pdf;

        public PhotoCard(String url, String name, boolean pdf) {
            this.url = url;
            this.name = name;
            this.pdf = pdf;
        }

        public String getUrl() {
            return url;
        }

        public String getName() {
            return name;
        }

        public boolean isPdf() {
            return pdf;
        }
    }

    public static final class DocumentCard {
        private final String title;
        private final String group;
        private final String status;
        private final String statusLabel;
        private final String fileName;
        private final String fileUrl;
        private final String stageUrl;
        private final boolean pdf;
        private final String icon;

        public DocumentCard(
                String title,
                String group,
                String status,
                String statusLabel,
                String fileName,
                String fileUrl,
                String stageUrl,
                boolean pdf,
                String icon
        ) {
            this.title = title;
            this.group = group;
            this.status = status;
            this.statusLabel = statusLabel;
            this.fileName = fileName;
            this.fileUrl = fileUrl;
            this.stageUrl = stageUrl;
            this.pdf = pdf;
            this.icon = icon;
        }

        public String getTitle() {
            return title;
        }

        public String getGroup() {
            return group;
        }

        public String getStatus() {
            return status;
        }

        public String getStatusLabel() {
            return statusLabel;
        }

        public String getFileName() {
            return fileName;
        }

        public String getFileUrl() {
            return fileUrl;
        }

        public String getStageUrl() {
            return stageUrl;
        }

        public boolean isPdf() {
            return pdf;
        }

        public String getIcon() {
            return icon;
        }
    }

    public static final class ShareFeatureGroup {
        private final String title;
        private final List<ShareFeature> features;

        public ShareFeatureGroup(String title, List<ShareFeature> features) {
            this.title = title;
            this.features = features == null ? Collections.<ShareFeature>emptyList() : features;
        }

        public String getTitle() {
            return title;
        }

        public List<ShareFeature> getFeatures() {
            return features;
        }
    }

    public static final class ShareFeature {
        private final String key;
        private final String label;
        private final String icon;
        private final boolean visible;

        public ShareFeature(String key, String label, String icon, boolean visible) {
            this.key = key;
            this.label = label;
            this.icon = icon;
            this.visible = visible;
        }

        public String getKey() {
            return key;
        }

        public String getLabel() {
            return label;
        }

        public String getIcon() {
            return icon;
        }

        public boolean isVisible() {
            return visible;
        }
    }

    public static final class PriceGroup {
        private final String title;
        private final List<SpecLine> lines;

        public PriceGroup(String title, List<SpecLine> lines) {
            this.title = title;
            this.lines = lines == null ? Collections.<SpecLine>emptyList() : lines;
        }

        public String getTitle() {
            return title;
        }

        public List<SpecLine> getLines() {
            return lines;
        }
    }

    public static final class PriceBuilder {
        private final String title;
        private final List<SpecLine> lines = new ArrayList<SpecLine>();

        public PriceBuilder(String title) {
            this.title = title;
        }

        public void add(String label, String value) {
            add(label, value, false);
        }

        public void addTotal(String label, String value) {
            add(label, value, true);
        }

        private void add(String label, String value, boolean total) {
            if (value == null || value.trim().isEmpty()) {
                return;
            }
            lines.add(new SpecLine(label, value.trim(), total));
        }

        public PriceGroup build() {
            if (lines.isEmpty()) {
                return null;
            }
            return new PriceGroup(title, lines);
        }
    }

    public static final class PlaceCard {
        private final String title;
        private final boolean present;
        private final String code;
        private final String name;
        private final String location;
        private final String statusLabel;
        private final String statusTone;
        private final String image;
        private final String openUrl;
        private final String openLabel;
        private final String emptyText;
        private final List<SpecLine> lines;

        public PlaceCard(
                String title,
                boolean present,
                String code,
                String name,
                String location,
                String statusLabel,
                String statusTone,
                String image,
                String openUrl,
                String openLabel,
                String emptyText,
                List<SpecLine> lines
        ) {
            this.title = title;
            this.present = present;
            this.code = code;
            this.name = name;
            this.location = location;
            this.statusLabel = statusLabel;
            this.statusTone = statusTone;
            this.image = image;
            this.openUrl = openUrl;
            this.openLabel = openLabel;
            this.emptyText = emptyText;
            this.lines = lines == null ? Collections.<SpecLine>emptyList() : lines;
        }

        public static PlaceCard empty(String title, String image, String emptyText) {
            return new PlaceCard(title, false, null, null, null, null, null, image, null, null, emptyText, null);
        }

        public String getTitle() {
            return title;
        }

        public boolean isPresent() {
            return present;
        }

        public String getCode() {
            return code;
        }

        public String getName() {
            return name;
        }

        public String getLocation() {
            return location;
        }

        public String getStatusLabel() {
            return statusLabel;
        }

        public String getStatusTone() {
            return statusTone;
        }

        public String getImage() {
            return image;
        }

        public String getOpenUrl() {
            return openUrl;
        }

        public String getOpenLabel() {
            return openLabel;
        }

        public String getEmptyText() {
            return emptyText;
        }

        public List<SpecLine> getLines() {
            return lines;
        }
    }
}
