package com.carsale.erp.shared.vehicle;

import lombok.RequiredArgsConstructor;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;

import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;

import com.carsale.erp.customspipeline.model.CustomsDocument;
import com.carsale.erp.customspipeline.service.CustomsDocumentService;
import com.carsale.erp.importpipeline.model.EquipmentInspection;
import com.carsale.erp.importpipeline.model.ExportCertificate;
import com.carsale.erp.importpipeline.model.GradeSearch;
import com.carsale.erp.importpipeline.model.InspectionCertificate;
import com.carsale.erp.importpipeline.model.PreShipmentInspection;
import com.carsale.erp.importpipeline.model.StandardsCertificate;
import com.carsale.erp.importpipeline.model.VehiclePhoto;
import com.carsale.erp.importpipeline.service.CertificateOfInspectionService;
import com.carsale.erp.importpipeline.service.EquipmentInspectionService;
import com.carsale.erp.importpipeline.service.ExportCertificateService;
import com.carsale.erp.importpipeline.service.GradeSearchService;
import com.carsale.erp.importpipeline.service.ImportProgressService;
import com.carsale.erp.shared.dto.ImportProgress;
import com.carsale.erp.importpipeline.service.PreShipmentService;
import com.carsale.erp.importpipeline.service.StandardsCertificateService;
import com.carsale.erp.importpipeline.service.VehiclePhotoService;
import com.carsale.erp.preparationpipeline.model.PreviousOwner;
import com.carsale.erp.preparationpipeline.model.RegistrationCertificate;
import com.carsale.erp.preparationpipeline.model.WorkshopJob;
import com.carsale.erp.preparationpipeline.model.WorkshopJobLine;
import com.carsale.erp.preparationpipeline.model.YardBay;
import com.carsale.erp.preparationpipeline.model.YardRecord;
import com.carsale.erp.preparationpipeline.service.PreviousOwnerService;
import com.carsale.erp.preparationpipeline.service.RegistrationCertificateService;
import com.carsale.erp.preparationpipeline.service.WorkshopService;
import com.carsale.erp.preparationpipeline.service.YardBayService;
import com.carsale.erp.preparationpipeline.service.YardService;
import com.carsale.erp.importpipeline.model.EquipmentInspection;
import com.carsale.erp.importpipeline.util.EquipmentInspectionFields;
import com.carsale.erp.importpipeline.util.EquipmentInspectionFields.FieldDef;
import com.carsale.erp.readypipeline.model.SaleListing;
import com.carsale.erp.shared.share.VehicleShareService;
import com.carsale.erp.readypipeline.model.SaleLocation;
import com.carsale.erp.readypipeline.service.SaleListingService;
import com.carsale.erp.readypipeline.service.SaleLocationService;
import com.carsale.erp.readypipeline.util.ReadyStageUrls;
import com.carsale.erp.shared.pipeline.FlowStage;
import com.carsale.erp.shared.service.SkippedStageService;
import com.carsale.erp.shared.utils.PipelineStageUtils;
import com.carsale.erp.shared.vehicle.VehicleSummary.DocumentCard;
import com.carsale.erp.shared.vehicle.VehicleSummary.PhotoCard;
import com.carsale.erp.shared.vehicle.VehicleSummary.PlaceCard;
import com.carsale.erp.shared.vehicle.VehicleSummary.PriceBuilder;
import com.carsale.erp.shared.vehicle.VehicleSummary.PriceGroup;
import com.carsale.erp.shared.vehicle.VehicleSummary.ShareFeature;
import com.carsale.erp.shared.vehicle.VehicleSummary.ShareFeatureGroup;
import com.carsale.erp.shared.vehicle.VehicleSummary.SpecLine;

@Service
@RequiredArgsConstructor
public class VehicleSummaryService {

    private final VehicleService vehicleService;
    private final ImportProgressService importProgressService;
    private final PreShipmentService preShipmentService;
    private final EquipmentInspectionService equipmentInspectionService;
    private final CertificateOfInspectionService certificateOfInspectionService;
    private final StandardsCertificateService standardsCertificateService;
    private final ExportCertificateService exportCertificateService;
    private final GradeSearchService gradeSearchService;
    private final VehiclePhotoService vehiclePhotoService;
    private final CustomsDocumentService customsDocumentService;
    private final SaleListingService saleListingService;
    private final SaleLocationService saleLocationService;
    private final YardService yardService;
    private final YardBayService yardBayService;
    private final RegistrationCertificateService registrationCertificateService;
    private final PreviousOwnerService previousOwnerService;
    private final SkippedStageService skippedStageService;
    private final WorkshopService workshopService;
    private final VehicleExtraCostService vehicleExtraCostService;


    public VehicleSummary build(String chassisNo) {
        if (chassisNo == null || chassisNo.trim().isEmpty()) {
            return null;
        }
        Vehicle vehicle = vehicleService.findByChassisNo(chassisNo.trim());
        if (vehicle == null) {
            return null;
        }
        String chassis = vehicle.getChassisNo();
        ImportProgress progress = importProgressService.progressFor(vehicle);
        CustomsDocument clearance = customsDocumentService.findByChassisNo(chassis);
        SaleListing listing = saleListingService.findByChassisNo(chassis);
        WorkshopJob workshop = workshopService.findByChassisNo(chassis);
        List<VehicleExtraCost> extraCosts = vehicleExtraCostService.findByChassisNo(chassis);

        List<PhotoCard> photos = photosFor(chassis);
        List<DocumentCard> documents = documentsFor(vehicle, progress, clearance, photos, chassis);
        List<PriceGroup> priceGroups = pricesFor(vehicle, clearance, listing, workshop, extraCosts);

        int onFile = 0;
        int pending = 0;
        int skipped = 0;
        for (DocumentCard document : documents) {
            if ("on-file".equals(document.getStatus())) {
                onFile++;
            } else if ("pending".equals(document.getStatus())) {
                pending++;
            } else {
                skipped++;
            }
        }
        int tracked = onFile + pending;
        int percent = tracked == 0 ? 100 : (onFile * 100 / tracked);

        return new VehicleSummary(
                vehicle,
                titleFor(vehicle),
                stageLabel(vehicle),
                text(vehicle.getStockNo()),
                onFile,
                pending,
                skipped,
                percent,
                totalCost(clearance, workshop, extraCosts),
                askingHighlight(listing),
                actualHighlight(listing),
                pricesEditable(listing),
                highlightsFor(vehicle),
                specsFor(vehicle),
                photos,
                documents,
                priceGroups,
                shareFeatureGroups(vehicle),
                notesFor(vehicle, listing),
                yardPlace(chassis, listing),
                salePlace(chassis, listing)
        );
    }

    private List<ShareFeatureGroup> shareFeatureGroups(Vehicle vehicle) {
        List<ShareFeatureGroup> groups = new ArrayList<ShareFeatureGroup>();
        if (vehicle == null || vehicle.getChassisNo() == null) {
            return groups;
        }
        try {
            EquipmentInspection equipment = equipmentInspectionService.findByChassisNo(vehicle.getChassisNo());
            if (equipment == null) {
                return groups;
            }
            Set<String> hidden = hiddenShareFeatureKeys(vehicle);
            BeanWrapper values = new BeanWrapperImpl(equipment);
            List<ShareFeature> comfort = new ArrayList<ShareFeature>();
            List<ShareFeature> exterior = new ArrayList<ShareFeature>();
            List<ShareFeature> safety = new ArrayList<ShareFeature>();
            for (FieldDef field : EquipmentInspectionFields.all()) {
                Object raw = values.getPropertyValue(field.getKey());
                String label = VehicleShareService.featureLabel(
                        field.getLabel(), raw == null ? null : String.valueOf(raw));
                if (label == null) {
                    continue;
                }
                ShareFeature feature = new ShareFeature(
                        field.getKey(),
                        label,
                        shareFeatureIcon(field.getKey()),
                        !hidden.contains(field.getKey())
                );
                if (EquipmentInspectionFields.safety().contains(field)) {
                    safety.add(feature);
                } else if (EquipmentInspectionFields.exterior().contains(field)) {
                    exterior.add(feature);
                } else {
                    comfort.add(feature);
                }
            }
            if (!comfort.isEmpty()) {
                groups.add(new ShareFeatureGroup("Comfort", comfort));
            }
            if (!exterior.isEmpty()) {
                groups.add(new ShareFeatureGroup("Exterior", exterior));
            }
            if (!safety.isEmpty()) {
                groups.add(new ShareFeatureGroup("Safety", safety));
            }
        } catch (RuntimeException ex) {
            return Collections.emptyList();
        }
        return groups;
    }

    private static Set<String> hiddenShareFeatureKeys(Vehicle vehicle) {
        String raw = vehicle.getHiddenShareFeatures();
        if (raw == null || raw.trim().isEmpty()) {
            return Collections.emptySet();
        }
        Set<String> keys = new LinkedHashSet<String>();
        for (String part : raw.split(",")) {
            if (part != null && !part.trim().isEmpty()) {
                keys.add(part.trim());
            }
        }
        return keys;
    }

    private static String shareFeatureIcon(String key) {
        if ("airConditioning".equals(key) || "airPureFilter".equals(key)) {
            return "fa-snowflake";
        }
        if ("powerSteering".equals(key) || "multifunctionSteeringWheel".equals(key)) {
            return "fa-dharmachakra";
        }
        if ("powerWindows".equals(key) || "sideSlidingWindows".equals(key)) {
            return "fa-window-maximize";
        }
        if ("absBrakingSystem".equals(key)) {
            return "fa-car-burst";
        }
        if ("driversAirbag".equals(key) || "passengerAirbag".equals(key)) {
            return "fa-shield-halved";
        }
        if ("alloyWheels".equals(key) || "wheelCoverHubCaps".equals(key)) {
            return "fa-circle-dot";
        }
        if ("navigation".equals(key)) {
            return "fa-location-dot";
        }
        if ("camera".equals(key)) {
            return "fa-camera";
        }
        if ("parkingSensor".equals(key)) {
            return "fa-satellite-dish";
        }
        if ("sunroof".equals(key) || "moonRoof".equals(key)) {
            return "fa-sun";
        }
        if ("leatherSeats".equals(key) || "seatPower".equals(key) || "revolvingSeat".equals(key)) {
            return "fa-chair";
        }
        if ("fogLights".equals(key) || "highMountStopLight".equals(key)) {
            return "fa-lightbulb";
        }
        if ("usbLink".equals(key) || "tv".equals(key) || "cd".equals(key) || "radioCassette".equals(key)) {
            return "fa-music";
        }
        return "fa-check";
    }

    private PlaceCard yardPlace(String chassis, SaleListing listing) {
        YardRecord record = yardService.findByChassisNo(chassis);
        String bayCode = record == null ? null : text(record.getBayNo());
        if (bayCode == null) {
            return PlaceCard.empty("Yard", "/images/hub/yard.jpg", "Not in a yard yet.");
        }
        boolean moved = listing != null && text(listing.getSaleCode()) != null;
        YardBay yard = yardBayService.findByCode(bayCode);
        String code = yard != null && text(yard.getBayCode()) != null ? yard.getBayCode() : bayCode;
        String name = yard != null && text(yard.getYardName()) != null ? yard.getYardName() : code;
        String location = yard != null ? text(yard.getLocation()) : null;
        if (location == null && record != null) {
            location = text(record.getYardSection());
        }
        List<SpecLine> lines = new ArrayList<SpecLine>();
        String arrived = record == null ? null : text(record.getArrivalDate());
        if (arrived != null) {
            lines.add(new SpecLine("Arrived", arrived));
        }
        String encoded = PipelineStageUtils.encode(code);
        String url = moved
                ? "/yards/" + encoded
                : "/yards/" + encoded + "/" + PipelineStageUtils.encode(chassis);
        return new PlaceCard(
                "Yard",
                true,
                code,
                name,
                location == null ? "—" : location,
                moved ? "Moved to sale" : "In yard",
                moved ? "gold" : "sea",
                "/images/hub/yard.jpg",
                url,
                "Open yard",
                null,
                lines
        );
    }

    private PlaceCard salePlace(String chassis, SaleListing listing) {
        String saleCode = listing == null ? null : text(listing.getSaleCode());
        if (saleCode == null) {
            return PlaceCard.empty("Sale", "/images/hub/sale.png", "Not assigned to a sale yet.");
        }
        SaleLocation sale = saleLocationService.findByCode(saleCode);
        String code = sale != null && text(sale.getSaleCode()) != null ? sale.getSaleCode() : saleCode;
        String name = sale != null && text(sale.getSaleName()) != null ? sale.getSaleName() : code;
        String location = text(listing.getSaleLocation());
        if (location == null && sale != null) {
            location = text(sale.getLocation());
        }
        List<SpecLine> lines = new ArrayList<SpecLine>();
        String actual = actualHighlight(listing);
        if (actual != null) {
            lines.add(new SpecLine("Actual price", actual));
        }
        String price = askingHighlight(listing);
        if (price != null) {
            lines.add(new SpecLine("Asking price", price));
        }
        String sellingDate = text(listing.getListedOn());
        if (sellingDate != null) {
            lines.add(new SpecLine("Selling date", sellingDate));
        }
        String buyer = text(listing.getBuyerFullName());
        if (buyer != null) {
            lines.add(new SpecLine("Buyer", buyer));
        }
        boolean sold = listing.isSold();
        return new PlaceCard(
                "Sale",
                true,
                code,
                name,
                location == null ? "—" : location,
                sold ? "Sold" : "On sale",
                sold ? "rust" : "sea",
                "/images/hub/sale.png",
                ReadyStageUrls.saleVehicle(code, chassis),
                "Open sale",
                null,
                lines
        );
    }

    private List<PhotoCard> photosFor(String chassis) {
        List<PhotoCard> photos = new ArrayList<PhotoCard>();
        List<VehiclePhoto> stored = vehiclePhotoService.list(chassis);
        int index = 1;
        for (VehiclePhoto photo : stored) {
            String storedName = text(photo.getStoredName());
            if (storedName == null) {
                continue;
            }
            String name = text(photo.getOriginalName());
            if (name == null) {
                name = "Photo " + index;
            }
            photos.add(new PhotoCard(
                    fileUrl("/photos/documents/", storedName),
                    name,
                    isPdf(photo.getContentType(), storedName)
            ));
            index++;
        }
        return photos;
    }

    private List<DocumentCard> documentsFor(
            Vehicle vehicle,
            ImportProgress progress,
            CustomsDocument clearance,
            List<PhotoCard> photos,
            String chassis
    ) {
        if (vehicle.getIntake() == VehicleIntake.LOCAL_REGISTERED) {
            return registeredDocuments(photos, chassis);
        }
        List<DocumentCard> documents = new ArrayList<DocumentCard>();
        PreShipmentInspection preship = preShipmentService.findByChassisNo(chassis);
        EquipmentInspection equipment = equipmentInspectionService.findByChassisNo(chassis);
        InspectionCertificate coi = certificateOfInspectionService.findByChassisNo(chassis);
        StandardsCertificate standards = standardsCertificateService.findByChassisNo(chassis);
        ExportCertificate exportCertificate = exportCertificateService.findByChassisNo(chassis);
        GradeSearch grade = gradeSearchService.findByChassisNo(chassis);
        RegistrationCertificate registration = registrationCertificateService.findByChassisNo(chassis);

        addDocument(
                documents, progress, "Auction sheet", "Import", "fa-solid fa-gavel",
                FlowStage.AUCTION.getStageKey(),
                text(vehicle.getSheetStoredName()) != null,
                vehicle.getSheetOriginalName(), vehicle.getSheetContentType(), vehicle.getSheetStoredName(),
                "/auction/documents/", "/import/", chassis
        );
        addDocument(
                documents, progress, "Pre-shipment certificate", "Import", "fa-solid fa-ship",
                FlowStage.PRESHIP.getStageKey(),
                preship != null && text(preship.getDocumentStoredName()) != null,
                preship == null ? null : preship.getDocumentOriginalName(),
                preship == null ? null : preship.getDocumentContentType(),
                preship == null ? null : preship.getDocumentStoredName(),
                "/shipping/documents/", "/shipping/", chassis
        );
        addDocument(
                documents, progress, "Equipment condition", "Import", "fa-solid fa-list-check",
                FlowStage.EQUIPMENT.getStageKey(),
                equipment != null && text(equipment.getDocumentStoredName()) != null,
                equipment == null ? null : equipment.getDocumentOriginalName(),
                equipment == null ? null : equipment.getDocumentContentType(),
                equipment == null ? null : equipment.getDocumentStoredName(),
                "/equipment/documents/", "/equipment/", chassis
        );
        addDocument(
                documents, progress, "Odometer certificate", "Import", "fa-solid fa-gauge-high",
                FlowStage.JEVIC.getStageKey(),
                clearance != null && text(clearance.getPage1StoredName()) != null,
                clearance == null ? null : clearance.getPage1OriginalName(),
                clearance == null ? null : clearance.getPage1ContentType(),
                clearance == null ? null : clearance.getPage1StoredName(),
                "/jevic/documents/", "/jevic/", chassis
        );
        addDocument(
                documents, progress, "Certificate of inspection", "Import", "fa-solid fa-clipboard-check",
                FlowStage.COI.getStageKey(),
                coi != null && text(coi.getDocumentStoredName()) != null,
                coi == null ? null : coi.getDocumentOriginalName(),
                coi == null ? null : coi.getDocumentContentType(),
                coi == null ? null : coi.getDocumentStoredName(),
                "/coi/documents/", "/coi/", chassis
        );
        addDocument(
                documents, progress, "Standards certificate", "Import", "fa-solid fa-shield-halved",
                FlowStage.STANDARDS.getStageKey(),
                standards != null && text(standards.getDocumentStoredName()) != null,
                standards == null ? null : standards.getDocumentOriginalName(),
                standards == null ? null : standards.getDocumentContentType(),
                standards == null ? null : standards.getDocumentStoredName(),
                "/standards/documents/", "/standards/", chassis
        );
        addDocument(
                documents, progress, "Export certificate", "Import", "fa-solid fa-file-export",
                FlowStage.EXPORT.getStageKey(),
                exportCertificate != null && text(exportCertificate.getDocumentStoredName()) != null,
                exportCertificate == null ? null : exportCertificate.getDocumentOriginalName(),
                exportCertificate == null ? null : exportCertificate.getDocumentContentType(),
                exportCertificate == null ? null : exportCertificate.getDocumentStoredName(),
                "/export/documents/", "/export/", chassis
        );
        addDocument(
                documents, progress, "Grade search", "Import", "fa-solid fa-star",
                FlowStage.GRADE.getStageKey(),
                grade != null && text(grade.getDocumentStoredName()) != null,
                grade == null ? null : grade.getDocumentOriginalName(),
                grade == null ? null : grade.getDocumentContentType(),
                grade == null ? null : grade.getDocumentStoredName(),
                "/grade/documents/", "/grade/", chassis
        );
        addDocument(
                documents, progress, "Vehicle images", "Import", "fa-solid fa-images",
                FlowStage.PHOTOS.getStageKey(),
                !photos.isEmpty(),
                photos.isEmpty() ? null : photos.size() + (photos.size() == 1 ? " image" : " images"),
                null,
                null,
                null, "/photos/", chassis
        );
        addDocument(
                documents, progress, "Working sheet", "Customs", "fa-solid fa-table",
                FlowStage.WORKSHEET.getStageKey(),
                clearance != null && text(clearance.getPage4StoredName()) != null,
                clearance == null ? null : clearance.getPage4OriginalName(),
                clearance == null ? null : clearance.getPage4ContentType(),
                clearance == null ? null : clearance.getPage4StoredName(),
                "/worksheet/documents/", "/worksheet/", chassis
        );
        addDocument(
                documents, null, "Bill of lading", "Customs", "fa-solid fa-file-lines",
                FlowStage.BILL_OF_LADING.getStageKey(),
                clearance != null && text(clearance.getPage5StoredName()) != null,
                clearance == null ? null : clearance.getPage5OriginalName(),
                clearance == null ? null : clearance.getPage5ContentType(),
                clearance == null ? null : clearance.getPage5StoredName(),
                "/bl/documents/", "/bl/", chassis
        );
        addDocument(
                documents, null, "Customs declaration(CUSDEC)", "Customs", "fa-solid fa-file-invoice",
                FlowStage.DECLARATION.getStageKey(),
                clearance != null && text(clearance.getPage2StoredName()) != null,
                clearance == null ? null : clearance.getPage2OriginalName(),
                clearance == null ? null : clearance.getPage2ContentType(),
                clearance == null ? null : clearance.getPage2StoredName(),
                "/declaration/documents/", "/declaration/", chassis
        );
        addDocument(
                documents, null, "Assessment notice", "Customs", "fa-solid fa-scale-balanced",
                FlowStage.ASSESSMENT.getStageKey(),
                clearance != null && text(clearance.getPage3StoredName()) != null,
                clearance == null ? null : clearance.getPage3OriginalName(),
                clearance == null ? null : clearance.getPage3ContentType(),
                clearance == null ? null : clearance.getPage3StoredName(),
                "/assessment/documents/", "/assessment/", chassis
        );
        boolean bookOnFile = registration != null && text(registration.getDocumentStoredName()) != null;
        addDocument(
                documents, null, "Vehicle book", "Sale", "fa-solid fa-id-card",
                FlowStage.REGISTRATION.getStageKey(),
                bookOnFile,
                registration == null ? null : registration.getDocumentOriginalName(),
                registration == null ? null : registration.getDocumentContentType(),
                registration == null ? null : registration.getDocumentStoredName(),
                "/workshop-yard/documents/", "/registration/", chassis
        );
        return documents;
    }

    private List<DocumentCard> registeredDocuments(List<PhotoCard> photos, String chassis) {
        List<DocumentCard> documents = new ArrayList<DocumentCard>();
        RegistrationCertificate registration = registrationCertificateService.findByChassisNo(chassis);
        boolean bookOnFile = registration != null && text(registration.getDocumentStoredName()) != null;
        String bookStored = registration == null ? null : registration.getDocumentStoredName();
        String encoded = UriUtils.encodePathSegment(chassis, StandardCharsets.UTF_8);
        addRegisteredDocument(
                documents,
                "Vehicle book",
                "fa-solid fa-id-card",
                SkippedStageService.REG_BOOK,
                bookOnFile,
                registration == null ? null : registration.getDocumentOriginalName(),
                registration == null ? null : registration.getDocumentContentType(),
                bookOnFile ? fileUrl("/workshop-yard/documents/", bookStored) : null,
                "/workshop-yard/" + encoded + "/certificate",
                chassis
        );
        addRegisteredDocument(
                documents,
                "Images",
                "fa-solid fa-images",
                SkippedStageService.REG_PHOTOS,
                !photos.isEmpty(),
                photos.isEmpty() ? null : photos.size() + (photos.size() == 1 ? " image" : " images"),
                null,
                null,
                "/registered/" + encoded + "/photos",
                chassis
        );
        PreviousOwner owner = previousOwnerService.findByChassisNo(chassis);
        boolean ownerOnFile = owner != null && text(owner.getDocumentStoredName()) != null;
        addRegisteredDocument(
                documents,
                "Owner document",
                "fa-solid fa-address-card",
                SkippedStageService.REG_OWNER,
                ownerOnFile,
                owner == null ? null : owner.getDocumentOriginalName(),
                owner == null ? null : owner.getDocumentContentType(),
                ownerOnFile ? fileUrl("/registered/documents/", owner.getDocumentStoredName()) : null,
                "/registered/" + encoded + "/owner",
                chassis
        );
        return documents;
    }

    private void addRegisteredDocument(
            List<DocumentCard> documents,
            String title,
            String icon,
            String stageKey,
            boolean onFile,
            String fileName,
            String contentType,
            String fileUrl,
            String stageUrl,
            String chassis
    ) {
        boolean skipped = !onFile && skippedStageService.isMarked(chassis, stageKey);
        String status;
        String statusLabel;
        if (onFile) {
            status = "on-file";
            statusLabel = "On file";
        } else if (skipped) {
            status = "skipped";
            statusLabel = "Skipped";
        } else {
            status = "pending";
            statusLabel = "Pending";
        }
        documents.add(new DocumentCard(
                title,
                "Registered",
                status,
                statusLabel,
                text(fileName),
                fileUrl,
                stageUrl,
                fileUrl != null && isPdf(contentType, fileName),
                icon
        ));
    }

    private void addDocument(
            List<DocumentCard> documents,
            ImportProgress progress,
            String title,
            String group,
            String icon,
            String stageKey,
            boolean onFile,
            String fileName,
            String contentType,
            String storedName,
            String filePrefix,
            String stagePath,
            String chassis
    ) {
        boolean skipped = !onFile && stageKey != null && (
                (progress != null && progress.isStageSkipped(stageKey))
                        || skippedStageService.isMarked(chassis, stageKey)
        );
        String status;
        String statusLabel;
        if (onFile) {
            status = "on-file";
            statusLabel = "On file";
        } else if (skipped) {
            status = "skipped";
            statusLabel = "Skipped";
        } else {
            status = "pending";
            statusLabel = "Pending";
        }
        String fileUrl = onFile && filePrefix != null ? fileUrl(filePrefix, storedName) : null;
        documents.add(new DocumentCard(
                title,
                group,
                status,
                statusLabel,
                text(fileName),
                fileUrl,
                stageUrl(stagePath, chassis),
                fileUrl != null && isPdf(contentType, storedName),
                icon
        ));
    }

    private List<PriceGroup> pricesFor(
            Vehicle vehicle,
            CustomsDocument clearance,
            SaleListing listing,
            WorkshopJob workshop,
            List<VehicleExtraCost> extraCosts
    ) {
        List<PriceGroup> groups = new ArrayList<PriceGroup>();
        PriceBuilder landing = new PriceBuilder("Landing");
        PriceBuilder invoice = new PriceBuilder("Customs declaration(CUSDEC)");
        PriceBuilder assessment = new PriceBuilder("Assessment");
        PriceBuilder worksheet = new PriceBuilder("Working sheet");
        PriceBuilder repairs = new PriceBuilder("Workshop");
        PriceBuilder extras = new PriceBuilder("Extra costs");
        PriceBuilder sale = new PriceBuilder("Sale");

        if (clearance != null) {
            landing.add("Landing cost (USD)", formatAmount(clearance.getLandingCostUsd()));
            landing.add("Exchange rate", clearance.getBlExchangeRate());
            landing.add("Landing cost (LKR)", formatAmount(clearance.getLandingCostLkr()));

            invoice.add("FOB", withCurrency(clearance.getInvoiceFob(), "JPY"));
            invoice.add("Freight", withCurrency(clearance.getInvoiceFreight(), "JPY"));
            invoice.add("Insurance", withCurrency(clearance.getInvoiceInsurance(), "JPY"));
            invoice.add("Other", withCurrency(clearance.getInvoiceOther(), "JPY"));
            invoice.addTotal("Invoice total", withCurrency(clearance.getInvoiceTotal(), "JPY"));
            invoice.add("Exchange rate", clearance.getExchangeRate());
            invoice.add("Value (NCY)", withCurrency(clearance.getValueNcy(), "LKR"));

            assessment.add("OTC", withCurrency(clearance.getAssessmentTaxOtc(), "LKR"));
            assessment.add("COM", withCurrency(clearance.getAssessmentTaxCom(), "LKR"));
            assessment.add("EXM", withCurrency(clearance.getAssessmentTaxExm(), "LKR"));
            assessment.add("CID", withCurrency(clearance.getAssessmentTaxCid(), "LKR"));
            assessment.add("SUR", withCurrency(clearance.getAssessmentTaxSur(), "LKR"));
            assessment.add("XID", withCurrency(clearance.getAssessmentTaxXid(), "LKR"));
            assessment.add("VAT", withCurrency(clearance.getAssessmentTaxVat(), "LKR"));
            assessment.add("VEL", withCurrency(clearance.getAssessmentTaxVel(), "LKR"));
            assessment.addTotal("Total assessed", withCurrency(clearance.getAssessmentTotalAssessed(), "LKR"));
            assessment.addTotal("Total paid", withCurrency(clearance.getAssessmentTotalPaid(), "LKR"));

            worksheet.add("Agents freight", formatAmount(clearance.getWorksheetAgentsFreight()));
            worksheet.add("Agents insurance", formatAmount(clearance.getWorksheetAgentsInsurance()));
            worksheet.add("B/L freight", formatAmount(clearance.getWorksheetBlFreightAmount()));
            worksheet.add("Website value", formatAmount(clearance.getWorksheetWebsiteValue()));
            worksheet.add("Local taxes", formatAmount(clearance.getWorksheetLocalTaxes()));
            worksheet.add("85% FOB", withCurrency(clearance.getWorksheetFobValue85(), clearance.getWorksheetFobValue85Currency()));
            worksheet.add("LC amount", formatAmount(clearance.getWorksheetLcAmount()));
            worksheet.add("Fiscal FOB", formatAmount(clearance.getWorksheetFiscalFob()));
            worksheet.add("Fiscal freight", formatAmount(clearance.getWorksheetFiscalFreight()));
            worksheet.add("Fiscal insurance", formatAmount(clearance.getWorksheetFiscalInsurance()));
            worksheet.add("Fiscal options", formatAmount(clearance.getWorksheetFiscalOptions()));
            worksheet.addTotal("Fiscal total", withCurrency(clearance.getWorksheetFiscalTotal(), clearance.getWorksheetFiscalTotalCurrency()));
        }

        addWorkshop(repairs, workshop);
        addExtraCosts(extras, extraCosts);

        sale.add("Recycle fee", formatAmount(vehicle.getRecycleFee()));
        if (listing != null) {
            sale.add("Actual price", formatAmount(listing.getActualPrice()));
            sale.add("Asking price", formatAmount(listing.getAskingPrice()));
            sale.add("Advertised price", formatAmount(listing.getAdvertisedPrice()));
        }

        addGroup(groups, landing.build());
        addGroup(groups, invoice.build());
        addGroup(groups, assessment.build());
        addGroup(groups, worksheet.build());
        addGroup(groups, repairs.build());
        addGroup(groups, extras.build());
        addGroup(groups, sale.build());
        return groups;
    }

    private static void addExtraCosts(PriceBuilder extras, List<VehicleExtraCost> costs) {
        if (costs == null) {
            return;
        }
        for (VehicleExtraCost cost : costs) {
            if (cost == null) {
                continue;
            }
            String reason = text(cost.getReason());
            String date = slashDate(text(cost.getCostDate()));
            String label = reason;
            if (date != null && reason != null) {
                label = date + " · " + reason;
            } else if (date != null) {
                label = date;
            }
            extras.add(label, formatAmount(cost.getAmount()));
        }
        BigDecimal total = VehicleExtraCostService.total(costs);
        if (total != null) {
            extras.addTotal("Extra costs total", formatAmount(total.toPlainString()));
        }
    }

    private static void addWorkshop(PriceBuilder repairs, WorkshopJob workshop) {
        if (workshop == null || workshop.getLines() == null) {
            return;
        }
        int index = 0;
        for (WorkshopJobLine line : workshop.getLines()) {
            if (line == null || line.isEmpty()) {
                continue;
            }
            String actual = text(line.getActualCost());
            if (actual == null) {
                continue;
            }
            index++;
            String name = text(line.getJobSummary());
            if (name == null) {
                name = "Repair " + index;
            }
            repairs.add(name, formatAmount(actual));
        }
        BigDecimal total = VehicleTotalCost.repairOf(workshop);
        if (total != null) {
            repairs.addTotal("Repair cost", formatAmount(total.toPlainString()));
        }
    }

    private static void addGroup(List<PriceGroup> groups, PriceGroup group) {
        if (group != null) {
            groups.add(group);
        }
    }

    private List<SpecLine> highlightsFor(Vehicle vehicle) {
        List<SpecLine> lines = new ArrayList<SpecLine>();
        addSpec(lines, "Year", vehicle.getYearValue());
        addSpec(lines, "Mileage", vehicle.getMileage());
        addSpec(lines, "Grade", vehicle.getGrade());
        addSpec(lines, "Transmission", vehicle.getTransmissionLabel());
        addSpec(lines, "Fuel", vehicle.getFuel());
        return lines;
    }

    private List<SpecLine> specsFor(Vehicle vehicle) {
        List<SpecLine> lines = new ArrayList<SpecLine>();
        lines.add(shown("Make", vehicle.getMake()));
        lines.add(shown("Model", vehicle.getModel()));
        lines.add(shown("Engine capacity", vehicle.getEngineCc()));
        lines.add(shown("Fuel type", vehicle.getFuel()));
        lines.add(shown("Exterior colour", vehicle.getColor()));
        lines.add(shown("Year (first registration)", vehicle.getYearValue()));
        lines.add(shown("Seating capacity", vehicle.getSeats()));
        lines.add(shown("Length", vehicle.getLengthCm()));
        lines.add(shown("Width", vehicle.getWidthCm()));
        lines.add(shown("Height", vehicle.getHeightCm()));
        lines.add(shown("Grade", vehicle.getGrade()));
        return lines;
    }

    private static SpecLine shown(String label, String value) {
        String text = text(value);
        return new SpecLine(label, text == null ? "—" : text);
    }

    private List<String> notesFor(Vehicle vehicle, SaleListing listing) {
        List<String> notes = new ArrayList<String>();
        addNote(notes, "Sales points", vehicle.getSalesPoints());
        addNote(notes, "Inspector notes", vehicle.getInspectorNotes());
        addNote(notes, "Notes", vehicle.getNotes());
        if (listing != null) {
            addNote(notes, "Listing notes", listing.getListingNotes());
        }
        return notes;
    }

    private static void addNote(List<String> notes, String label, String value) {
        String text = text(value);
        if (text != null) {
            notes.add(label + ": " + text);
        }
    }

    private static void addSpec(List<SpecLine> lines, String label, String value) {
        String text = text(value);
        if (text != null) {
            lines.add(new SpecLine(label, text));
        }
    }

    private static String titleFor(Vehicle vehicle) {
        String model = text(vehicle.getModel());
        String make = text(vehicle.getMake());
        String name;
        if (model != null && make != null && model.toLowerCase().indexOf(make.toLowerCase()) < 0) {
            name = make + " " + model;
        } else if (model != null) {
            name = model;
        } else if (make != null) {
            name = make;
        } else {
            name = "Vehicle";
        }
        return name;
    }

    private static String stageLabel(Vehicle vehicle) {
        if (vehicle.getStage() == null) {
            return VehicleStage.PURCHASED.getDisplayName();
        }
        return vehicle.getStage().getDisplayName();
    }

    private static String totalCost(
            CustomsDocument clearance,
            WorkshopJob workshop,
            List<VehicleExtraCost> extraCosts
    ) {
        BigDecimal total = VehicleTotalCost.sum(
                VehicleTotalCost.of(clearance, workshop).getTotal(),
                VehicleExtraCostService.total(extraCosts)
        );
        return total == null ? null : formatAmount(total.toPlainString());
    }

    private static String askingHighlight(SaleListing listing) {
        if (listing == null) {
            return null;
        }
        String asking = text(listing.getAskingPrice());
        if (asking != null) {
            return formatAmount(asking);
        }
        String advertised = text(listing.getAdvertisedPrice());
        return advertised == null ? null : formatAmount(advertised);
    }

    private static String actualHighlight(SaleListing listing) {
        if (listing == null) {
            return null;
        }
        String actual = text(listing.getActualPrice());
        if (actual != null) {
            return formatAmount(actual);
        }
        String asking = text(listing.getAskingPrice());
        return asking == null ? null : formatAmount(asking);
    }

    private static boolean pricesEditable(SaleListing listing) {
        return listing != null && text(listing.getSaleCode()) != null;
    }

    private static String withCurrency(String amount, String currency) {
        String value = formatAmount(amount);
        if (value == null) {
            return null;
        }
        String unit = text(currency);
        if (unit == null || value.toUpperCase(Locale.ROOT).indexOf(unit.toUpperCase(Locale.ROOT)) >= 0) {
            return value;
        }
        return value + " " + unit;
    }

    static String formatAmount(String raw) {
        String value = text(raw);
        if (value == null) {
            return null;
        }
        String cleaned = value.replace(",", "").replaceAll("[^0-9.\\-]", "").trim();
        if (cleaned.isEmpty() || "-".equals(cleaned) || ".".equals(cleaned)) {
            return value;
        }
        try {
            BigDecimal number = new BigDecimal(cleaned).setScale(2, RoundingMode.HALF_UP);
            DecimalFormat formatter = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
            String formatted = formatter.format(number);
            String trailing = value.replaceAll("^[\\s0-9,.-]+", "").trim();
            return trailing.isEmpty() ? formatted : formatted + " " + trailing;
        } catch (NumberFormatException ex) {
            return value;
        }
    }

    private static String fileUrl(String prefix, String storedName) {
        String name = text(storedName);
        if (name == null) {
            return null;
        }
        return prefix + UriUtils.encodePathSegment(name, StandardCharsets.UTF_8);
    }

    private static String stageUrl(String path, String chassis) {
        return path + UriUtils.encodePathSegment(chassis, StandardCharsets.UTF_8);
    }

    private static boolean isPdf(String contentType, String storedName) {
        if (contentType != null && contentType.toLowerCase().indexOf("pdf") >= 0) {
            return true;
        }
        return storedName != null && storedName.toLowerCase().endsWith(".pdf");
    }

    private static String text(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String slashDate(String value) {
        if (value == null || !value.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return value;
        }
        return value.replace('-', '/');
    }
}
