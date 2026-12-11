package com.carsale.erp.shared.document.document;

import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.carsale.erp.importpipeline.util.EquipmentInspectionFields;
import com.carsale.erp.shared.document.DocumentParser;
import com.carsale.erp.shared.dto.SaleProgress;
import com.carsale.erp.shared.ocr.DocumentAiClient;
import com.carsale.erp.shared.utils.Utils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.carsale.erp.importpipeline.util.AuctionParseResult;
import com.carsale.erp.importpipeline.util.EquipmentInspectionFields.FieldDef;
import com.carsale.erp.shared.regex.RegexConstants;

@Service
public class EquipmentInspectionParser implements DocumentParser {

    public static final String DEFAULT_JEVIC_PROCESSOR_ID = "484113bc4ebd7cab";
    public static final String DOC_TYPE_JEVIC = "JEVIC";
    public static final String DOC_TYPE_JAAI = "JAAI";
    public static final String DOC_TYPE_UNKNOWN = "UNKNOWN";

    private static final Map<String, String> JEVIC_TYPE_TO_FIELD = new LinkedHashMap<>();

    static {
        // Vehicle details
        JEVIC_TYPE_TO_FIELD.put("chassis_number", "chassisNo");

        // Interior equipment
        JEVIC_TYPE_TO_FIELD.put("sunroof", "sunroof");
        JEVIC_TYPE_TO_FIELD.put("moon_roof", "moonRoof");
        JEVIC_TYPE_TO_FIELD.put("cigarette_lighter", "cigaretteLighter");
        JEVIC_TYPE_TO_FIELD.put("power_steering", "powerSteering");
        JEVIC_TYPE_TO_FIELD.put("power_windows", "powerWindows");
        JEVIC_TYPE_TO_FIELD.put("central_locking", "centralLocking");
        JEVIC_TYPE_TO_FIELD.put("leather_seats", "leatherSeats");
        JEVIC_TYPE_TO_FIELD.put("revolving_seat", "revolvingSeat");
        JEVIC_TYPE_TO_FIELD.put("seat_power", "seatPower");
        JEVIC_TYPE_TO_FIELD.put("seat_memory_massager", "seatMemoryMassager");
        JEVIC_TYPE_TO_FIELD.put("camera", "camera");
        JEVIC_TYPE_TO_FIELD.put("air_conditioning", "airConditioning");
        JEVIC_TYPE_TO_FIELD.put("air_pure_filter", "airPureFilter");
        JEVIC_TYPE_TO_FIELD.put("navigation", "navigation");
        JEVIC_TYPE_TO_FIELD.put("tv", "tv");
        JEVIC_TYPE_TO_FIELD.put("radio_cassette", "radioCassette");
        JEVIC_TYPE_TO_FIELD.put("cd", "cd");
        JEVIC_TYPE_TO_FIELD.put("md", "md");
        JEVIC_TYPE_TO_FIELD.put("cd_changer", "cdChanger");
        JEVIC_TYPE_TO_FIELD.put("usb_link", "usbLink");
        JEVIC_TYPE_TO_FIELD.put("rear_speakers", "rearSpeakers");
        JEVIC_TYPE_TO_FIELD.put("floor_mats", "floorMats");
        JEVIC_TYPE_TO_FIELD.put("multifunction_steering_wheel", "multifunctionSteeringWheel");
        JEVIC_TYPE_TO_FIELD.put("power_shutters", "powerShutters");
        JEVIC_TYPE_TO_FIELD.put("parking_sensor", "parkingSensor");

        // Exterior equipment
        JEVIC_TYPE_TO_FIELD.put("bull_bars_grill_guard", "bullBarsGrillGuard");
        JEVIC_TYPE_TO_FIELD.put("rear_tyre_rack", "rearTyreRack");
        JEVIC_TYPE_TO_FIELD.put("rear_wipers", "rearWipers");
        JEVIC_TYPE_TO_FIELD.put("roof_rail", "roofRail");
        JEVIC_TYPE_TO_FIELD.put("hood_roof_rack", "hoodRoofRack");
        JEVIC_TYPE_TO_FIELD.put("body_kit_front", "bodyKitFront");
        JEVIC_TYPE_TO_FIELD.put("body_kit_side", "bodyKitSide");
        JEVIC_TYPE_TO_FIELD.put("body_kit_rear", "bodyKitRear");
        JEVIC_TYPE_TO_FIELD.put("alloy_wheels", "alloyWheels");
        JEVIC_TYPE_TO_FIELD.put("radio_antenna", "radioAntenna");
        JEVIC_TYPE_TO_FIELD.put("high_mount_stop_light", "highMountStopLight");
        JEVIC_TYPE_TO_FIELD.put("bumpers", "bumpers");
        JEVIC_TYPE_TO_FIELD.put("door_visor", "doorVisor");
        JEVIC_TYPE_TO_FIELD.put("mud_guard_tyre_flaps", "mudGuardTyreFlaps");
        JEVIC_TYPE_TO_FIELD.put("wheel_cover_hub_caps", "wheelCoverHubCaps");
        JEVIC_TYPE_TO_FIELD.put("side_sliding_windows", "sideSlidingWindows");
        JEVIC_TYPE_TO_FIELD.put("side_steps", "sideSteps");
        JEVIC_TYPE_TO_FIELD.put("roll_bars_roller_bar", "rollBars");
        JEVIC_TYPE_TO_FIELD.put("solar_power", "solarPower");
        JEVIC_TYPE_TO_FIELD.put("rear_protector_bar_bull_bar", "rearProtectorBar");
        JEVIC_TYPE_TO_FIELD.put("rear_spare_tyre_cover_hard", "rearSpareTyreCover");
        JEVIC_TYPE_TO_FIELD.put("lights_fog", "fogLights");
        JEVIC_TYPE_TO_FIELD.put("fender_mirror", "fenderMirror");
        JEVIC_TYPE_TO_FIELD.put("power_mirror", "powerMirror");
        JEVIC_TYPE_TO_FIELD.put("winch", "winch");
        JEVIC_TYPE_TO_FIELD.put("power_door", "powerDoor");
        JEVIC_TYPE_TO_FIELD.put("rear_cargo_bed_cover", "rearCargoBedCover");
        JEVIC_TYPE_TO_FIELD.put("canopy_pick_up", "canopy");
        JEVIC_TYPE_TO_FIELD.put("truck_body_cab_type", "truckCabType");
        JEVIC_TYPE_TO_FIELD.put("truck_body_trailer_type", "truckTrailerType");
        JEVIC_TYPE_TO_FIELD.put("truck_body_bed_liner", "truckBedLiner");
        JEVIC_TYPE_TO_FIELD.put("crane_unic_tadano_hiab", "truckCrane");
        JEVIC_TYPE_TO_FIELD.put("electric_curtain", "truckElectricCurtain");
        JEVIC_TYPE_TO_FIELD.put("freezer_unit", "truckFreezerUnit");

        // Safety equipment
        JEVIC_TYPE_TO_FIELD.put("drivers_airbag", "driversAirbag");
        JEVIC_TYPE_TO_FIELD.put("passenger_airbag", "passengerAirbag");
        JEVIC_TYPE_TO_FIELD.put("abs_braking_system", "absBrakingSystem");
        JEVIC_TYPE_TO_FIELD.put("handicap_options", "handicapOptions");
        JEVIC_TYPE_TO_FIELD.put("tyre_wrench", "tyreWrench");
        JEVIC_TYPE_TO_FIELD.put("jack", "jack");
        JEVIC_TYPE_TO_FIELD.put("charging_cable", "chargingCable");
        JEVIC_TYPE_TO_FIELD.put("puncture_kit", "punctureKit");
    }

    private final String processorId;

    public EquipmentInspectionParser() {
        this(DEFAULT_JEVIC_PROCESSOR_ID);
    }

    @Autowired
    public EquipmentInspectionParser(
            @Value("${app.ocr.documentAi.equipmentConditionJevicProcessorId:" + DEFAULT_JEVIC_PROCESSOR_ID + "}") String processorId
    ) {
        this.processorId = (processorId == null || processorId.trim().isEmpty())
                ? DEFAULT_JEVIC_PROCESSOR_ID
                : processorId.trim();
    }

    public static String detectDocumentType(String text) {
        if (text == null || text.trim().isEmpty()) {
            return DOC_TYPE_UNKNOWN;
        }
        String upper = text.toUpperCase(Locale.ROOT);
        boolean hasJevic = upper.contains("JEVIC")
                || (upper.contains("INTERIOR EQUIPMENT") && upper.contains("EXTERIOR EQUIPMENT"))
                || (upper.contains("INTERIOR EQUIPMENT") && upper.contains("SAFETY EQUIPMENT"));
        if (hasJevic) {
            return DOC_TYPE_JEVIC;
        }
        boolean hasJaai = upper.contains("JAAI")
                || upper.contains("JAPAN AUTO APPRAISAL INSTITUTE")
                || upper.contains("LIST ACCESSORIES SHEET");
        if (hasJaai) {
            return DOC_TYPE_JAAI;
        }
        return DOC_TYPE_UNKNOWN;
    }

    public AuctionParseResult parsePage(String text) {
        AuctionParseResult result = AuctionParseResult.builder().rawText(text).build();
        if (text == null || text.trim().isEmpty()) {
            result.setSuccess(false);
            result.setMessage("The equipment condition document was empty.");
            return result;
        }

        if (DOC_TYPE_JAAI.equals(detectDocumentType(text))) {
            result.setSuccess(false);
            result.setMessage("Detected JAAI vehicle condition report. Automatic extraction is currently enabled for JEVIC certificates only; please fill the form manually.");
            return result;
        }

        String normalized = normalize(text);
        String interiorText = section(normalized, "INTERIOR EQUIPMENT", "EXTERIOR EQUIPMENT", "SAFETY EQUIPMENT");
        String exteriorText = section(normalized, "EXTERIOR EQUIPMENT", "SAFETY EQUIPMENT", "INTERIOR EQUIPMENT");
        String safetyText = section(normalized, "SAFETY EQUIPMENT", "TYRE", "MECHANISM", "CONDITION", "RADIATION");
        String bodyKitText = section(normalized, "Body Kit", "Alloy Wheels", "Radio Antenna");
        String truckText = section(normalized, "Truck Body", "SAFETY EQUIPMENT", "Drivers Airbag", "Driver's Airbag");

        for (FieldDef field : EquipmentInspectionFields.interior()) {
            result.put(field.getKey(), Utils.firstNonNull(
                    extractValue(interiorText, field),
                    extractValue(normalized, field)
            ));
        }
        for (FieldDef field : EquipmentInspectionFields.exterior()) {
            String scoped = scopedText(field, exteriorText, bodyKitText, truckText, normalized);
            result.put(field.getKey(), Utils.firstNonNull(
                    extractValue(scoped, field),
                    extractValue(normalized, field)
            ));
        }
        for (FieldDef field : EquipmentInspectionFields.safety()) {
            result.put(field.getKey(), Utils.firstNonNull(
                    extractValue(safetyText, field),
                    extractValue(normalized, field)
            ));
        }

        if (result.getFields().isEmpty()) {
            result.setSuccess(false);
            result.setMessage("Could not read equipment fields. You can fill the form manually.");
            return result;
        }

        result.setSuccess(true);
        result.setMessage("Filled " + result.getFields().size() + " equipment fields from the document.");
        return result;
    }

    @Override
    public AuctionParseResult parsePage(DocumentAiClient.DocumentAiResult documentAi) {
        if (documentAi == null) {
            return null;
        }
        String rawText = documentAi.getText();
        String docType = detectDocumentType(rawText);
        AuctionParseResult result = AuctionParseResult.builder().rawText(rawText).build();

        if (DOC_TYPE_JAAI.equals(docType)) {
            result.setSuccess(false);
            result.setMessage("Detected JAAI vehicle condition report. Automatic extraction is currently enabled for JEVIC certificates only; please fill the form manually.");
            return result;
        }

        List<SaleProgress.DocumentAiEntity> entities = documentAi.getEntities();
        if (entities != null) {
            for (SaleProgress.DocumentAiEntity entity : entities) {
                if (entity == null || entity.getType() == null || entity.getValue() == null) {
                    continue;
                }
                String key = JEVIC_TYPE_TO_FIELD.get(entity.getType().trim().toLowerCase(Locale.ROOT));
                if (key == null) {
                    continue;
                }
                String value = "chassisNo".equals(key)
                        ? entity.getValue().trim().toUpperCase(Locale.ROOT)
                        : normalizeValue(entity.getValue());
                if (value != null && !value.trim().isEmpty()) {
                    result.put(key, value);
                }
            }
        }

        if (result.getFields().isEmpty()) {
            return parsePage(rawText);
        }

        result.setSuccess(true);
        String prefix = DOC_TYPE_JEVIC.equals(docType) ? "Detected JEVIC certificate — filled " : "Filled ";
        result.setMessage(prefix + result.getFields().size() + " equipment fields from the document.");
        return result;
    }

    @Override
    public String getProcessorId() {
        return this.processorId;
    }

    @Override
    public String getDocumentName() {
        return "equipment inspection";
    }

    @Override
    public String getOcrLanguage() {
        return "";
    }

    private String scopedText(FieldDef field, String exteriorText, String bodyKitText, String truckText, String fullText) {
        if (EquipmentInspectionFields.GROUP_BODY_KIT.equals(field.getGroup())) {
            return firstNonEmpty(bodyKitText, exteriorText, fullText);
        }
        if (EquipmentInspectionFields.GROUP_TRUCK_BODY.equals(field.getGroup())) {
            return firstNonEmpty(truckText, exteriorText, fullText);
        }
        return firstNonEmpty(exteriorText, fullText);
    }

    private String extractValue(String text, FieldDef field) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        String[] aliases = field.getAliases().clone();
        Arrays.sort(aliases, Comparator.comparingInt(String::length).reversed());
        for (String alias : aliases) {
            String value = extractAfterLabel(text, alias);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private String extractAfterLabel(String text, String label) {
        Pattern labelPattern = RegexConstants.Labeled.ignoreCaseAtWordBoundary(label);
        Matcher labels = labelPattern.matcher(text);
        while (labels.find()) {
            String tail = text.substring(labels.end());
            Matcher value = RegexConstants.Equipment.VALUE_AFTER_LABEL.matcher(tail);
            if (value.lookingAt()) {
                return normalizeValue(value.group(1));
            }
        }
        return null;
    }

    private String section(String text, String start, String... ends) {
        Pattern startPattern = RegexConstants.Labeled.quotedTextIgnoreCase(start);
        Matcher startMatcher = startPattern.matcher(text);
        if (!startMatcher.find()) {
            return "";
        }
        int from = startMatcher.start();
        int to = text.length();
        for (String end : ends) {
            Pattern endPattern = RegexConstants.Labeled.quotedTextIgnoreCase(end);
            Matcher endMatcher = endPattern.matcher(text);
            if (endMatcher.find(startMatcher.end()) && endMatcher.start() < to && endMatcher.start() > from) {
                to = endMatcher.start();
            }
        }
        return text.substring(from, to);
    }

    private String normalize(String text) {
        String value = text.replace('\u00a0', ' ');
        value = value.replace("\r\n", "\n").replace('\r', '\n');
        value = value.replaceAll(RegexConstants.Text.TABS, " ");
        value = value.replaceAll(RegexConstants.Text.SPACES, " ");
        return value;
    }

    private String normalizeValue(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim().replaceAll(RegexConstants.Text.WHITESPACE, " ");
        return Utils.getNormalizedValue(trimmed.toUpperCase().replace(" ", ""));
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value;
            }
        }
        return "";
    }
}
