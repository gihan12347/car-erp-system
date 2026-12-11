package com.carsale.erp.shared.document.document;

import com.carsale.erp.shared.dto.SaleProgress;
import com.carsale.erp.shared.ocr.DocumentAiClient;
import com.carsale.erp.shared.ocr.DocumentAiConstants;
import com.carsale.erp.shared.utils.Utils;
import com.carsale.erp.shared.regex.RegexConstants;
import com.carsale.erp.importpipeline.util.AuctionParseResult;
import com.carsale.erp.importpipeline.util.AuctionSheetEnglish;
import com.carsale.erp.shared.ocr.JapaneseTextTranslator;
import com.carsale.erp.shared.document.DocumentParser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class WorkingSheet implements DocumentParser {

    private static final Map<String, String> TYPE_TO_FIELD = new LinkedHashMap<>();
    private static final Set<String> DATE_FIELDS = new HashSet<>();

    static {
        TYPE_TO_FIELD.put("document_identifier", "worksheetRef");
        TYPE_TO_FIELD.put("hs_code", "worksheetHsCode");
        TYPE_TO_FIELD.put("type_of_vehicle", "worksheetVehicleType");
        TYPE_TO_FIELD.put("reference_no", "worksheetReferenceNo");
        TYPE_TO_FIELD.put("name_of_vessel", "worksheetVesselName");
        TYPE_TO_FIELD.put("chassis_nos", "worksheetChassisNo");
        TYPE_TO_FIELD.put("agents_fob_amount", "worksheetAgentsFob");
        TYPE_TO_FIELD.put("agents_fob_calculation", "worksheetAgentsFobCalc");
        TYPE_TO_FIELD.put("agents_freight", "worksheetAgentsFreight");
        TYPE_TO_FIELD.put("agents_insurance", "worksheetAgentsInsurance");
        TYPE_TO_FIELD.put("invoiced_fob", "worksheetInvoicedFob");
        TYPE_TO_FIELD.put("invoiced_freight", "worksheetInvoicedFreight");
        TYPE_TO_FIELD.put("invoiced_insurance", "worksheetInvoicedInsurance");
        TYPE_TO_FIELD.put("total_value_of_options", "worksheetOptionsValue");
        TYPE_TO_FIELD.put("bl_freight_details", "worksheetBlFreightCalc");
        TYPE_TO_FIELD.put("date_of_bl", "worksheetBlDate");
        TYPE_TO_FIELD.put("date_of_manufacture", "worksheetManufactureDate");
        TYPE_TO_FIELD.put("age_difference_for_icl", "worksheetAgeDifference");
        TYPE_TO_FIELD.put("date_of_1st_registration", "worksheetFirstRegistrationDate");
        TYPE_TO_FIELD.put("website_value", "worksheetWebsiteValue");
        TYPE_TO_FIELD.put("local_taxes", "worksheetLocalTaxes");
        TYPE_TO_FIELD.put("fifteen_percent_of_value", "worksheetFifteenPercent");
        TYPE_TO_FIELD.put("fob_value_85_percent", "worksheetFobValue85");
        TYPE_TO_FIELD.put("fob_value_currency", "worksheetFobValue85Currency");
        TYPE_TO_FIELD.put("lc_no", "worksheetLcNo");
        TYPE_TO_FIELD.put("lc_amount", "worksheetLcAmount");
        TYPE_TO_FIELD.put("lc_bank", "worksheetLcBank");
        TYPE_TO_FIELD.put("importer_name", "worksheetLcImporter");
        TYPE_TO_FIELD.put("lc_date_of_issue", "worksheetLcIssueDate");
        TYPE_TO_FIELD.put("lc_date_of_expiry", "worksheetLcExpiryDate");
        TYPE_TO_FIELD.put("lc_date_of_amendment", "worksheetLcAmendmentDate");
        TYPE_TO_FIELD.put("declarant_company", "worksheetClearingAgent");
        TYPE_TO_FIELD.put("cha_no", "worksheetChaNo");
        TYPE_TO_FIELD.put("fob_for_fiscal_levies", "worksheetFiscalFob");
        TYPE_TO_FIELD.put("freight_charges_for_fiscal_levies", "worksheetFiscalFreight");
        TYPE_TO_FIELD.put("insurance_charges_for_fiscal_levies", "worksheetFiscalInsurance");
        TYPE_TO_FIELD.put("value_of_options_for_fiscal_levies", "worksheetFiscalOptions");
        TYPE_TO_FIELD.put("total_value_for_fiscal_levies", "worksheetFiscalTotal");
        TYPE_TO_FIELD.put("total_value_for_fiscal_levies_currency", "worksheetFiscalTotalCurrency");
        TYPE_TO_FIELD.put("checked_by", "worksheetCheckedBy");
        TYPE_TO_FIELD.put("name_of_the_appraiser", "worksheetAppraiserName");

        DATE_FIELDS.add("worksheetBlDate");
        DATE_FIELDS.add("worksheetManufactureDate");
        DATE_FIELDS.add("worksheetFirstRegistrationDate");
        DATE_FIELDS.add("worksheetLcIssueDate");
        DATE_FIELDS.add("worksheetLcExpiryDate");
        DATE_FIELDS.add("worksheetLcAmendmentDate");
    }

    private final String processorId;

    public WorkingSheet(
            @Value("${app.ocr.documentAi.workingSheetProcessorId:}") String processorId
    ) {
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
        List<SaleProgress.DocumentAiEntity> entities = documentAi.getEntities();
        if (entities != null) {
            for (SaleProgress.DocumentAiEntity entity : entities) {
                if (entity == null) {
                    continue;
                }
                String field = mapType(entity.getType());
                if (field == null || result.getFields().containsKey(field)) {
                    continue;
                }
                String value = cleanDocumentAiValue(field, entity.getValue());
                if (value == null) {
                    continue;
                }
                result.put(field, value);
            }
        }
        fillDateTableFromText(result, documentAi.getText());
        if (!result.getFields().containsKey("worksheetBlFreightAmount")) {
            String amount = lastAmount(result.getFields().get("worksheetBlFreightCalc"));
            if (amount != null) {
                result.put("worksheetBlFreightAmount", amount);
            }
        }
        Utils.finish(result, "Document AI (working sheet)");
        return result;
    }

    @Override
    public String getProcessorId() {
        return this.processorId;
    }

    @Override
    public String getOcrLanguage() {
        return "eng";
    }

    static String mapType(String type) {
        if (type == null || type.trim().isEmpty()) {
            return null;
        }
        String key = type.trim().toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        String mapped = TYPE_TO_FIELD.get(key);
        if (mapped != null) {
            return mapped;
        }
        int slash = key.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < key.length()) {
            return TYPE_TO_FIELD.get(key.substring(slash + 1));
        }
        return null;
    }

    static String cleanDocumentAiValue(String field, String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().replaceAll(RegexConstants.Text.WHITESPACE, " ");
        value = value.replaceAll(RegexConstants.Text.LEADING_PUNCT, "")
                .replaceAll(RegexConstants.Text.TRAILING_PUNCT, "")
                .trim();
        if (value.isEmpty() || "-".equals(value) || ":".equals(value)) {
            return null;
        }
        if ("worksheetAgeDifference".equals(field)) {
            return formatAgeDifference(value);
        }
        if (DATE_FIELDS.contains(field)) {
            return toDate(value);
        }
        return value;
    }

    static String formatAgeDifference(String raw) {
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("year") || lower.contains("month") || lower.contains("day")) {
            return raw;
        }
        Matcher parts = Pattern.compile("(\\d+)").matcher(raw);
        List<Integer> nums = new ArrayList<>();
        while (parts.find() && nums.size() < 3) {
            nums.add(Integer.valueOf(parts.group(1)));
        }
        if (nums.size() == 3 && nums.get(0) < 100) {
            return nums.get(0) + " years " + nums.get(1) + " months " + nums.get(2) + " days";
        }
        return raw;
    }

    private static final Pattern SPACE_YMD_PATTERN = Pattern.compile("^((?:19|20)\\d{2})\\s+(\\d{1,2})\\s+(\\d{1,2})$");
    private static final Pattern TABLE_ROW_LABEL_PATTERN = Pattern.compile(
            "(Date\\s+of\\s+B/?L|Date\\s+of\\s+Manufacture|Age\\s+Difference\\s+for\\s+I\\.?C\\.?L\\.?|Date\\s+of\\s+1st\\s+Registration)",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TABLE_END_PATTERN = Pattern.compile(
            "(?:Computation\\s+of\\s+Value|Website\\s+Value|15\\s*%\\s+of\\s+Value|DETAILS\\s+OF\\s+THE\\s+LC)",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TABLE_INT_PATTERN = Pattern.compile("(?<!\\d)(\\d{1,4})(?!\\s*%|\\d)");
    private static final Pattern AGE_DAYS_PATTERN = Pattern.compile("(\\d+)\\s*days?", Pattern.CASE_INSENSITIVE);

    static String toDate(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().replaceAll("\\s+", " ");
        Matcher isoDateTime = RegexConstants.Dates.ISO_DATE_TIME_PATTERN.matcher(value);
        if (isoDateTime.matches()) {
            return isoDateTime.group(1);
        }
        Matcher iso = RegexConstants.Dates.ISO_DATE_PATTERN.matcher(value);
        if (iso.find()) {
            return iso.group();
        }
        Matcher spaceYmd = SPACE_YMD_PATTERN.matcher(value);
        if (spaceYmd.matches()) {
            int year = Integer.parseInt(spaceYmd.group(1));
            int month = Integer.parseInt(spaceYmd.group(2));
            int day = Integer.parseInt(spaceYmd.group(3));
            if (month >= 1 && month <= 12 && day >= 1 && day <= 31) {
                return Utils.formatDate(year, month, day);
            }
        }
        String full = ExportCertificateParser.extractFullIsoDate(value);
        if (full != null) {
            return full;
        }
        return value;
    }

    static void fillDateTableFromText(AuctionParseResult result, String rawText) {
        if (result == null || rawText == null || rawText.trim().isEmpty()) {
            return;
        }
        boolean needsBl = isIncompleteDate(result.getFields().get("worksheetBlDate"));
        boolean needsMfg = isIncompleteDate(result.getFields().get("worksheetManufactureDate"));
        boolean needsFirstReg = isIncompleteDate(result.getFields().get("worksheetFirstRegistrationDate"));
        if (!needsBl && !needsMfg && !needsFirstReg) {
            return;
        }

        Matcher labelMatcher = TABLE_ROW_LABEL_PATTERN.matcher(rawText);
        List<String> labels = new ArrayList<>();
        List<Integer> labelStarts = new ArrayList<>();
        List<Integer> labelEnds = new ArrayList<>();
        while (labelMatcher.find()) {
            labels.add(labelMatcher.group(1).toLowerCase(Locale.ROOT));
            labelStarts.add(labelMatcher.start());
            labelEnds.add(labelMatcher.end());
        }
        if (labels.isEmpty()) {
            return;
        }

        int tableEnd = rawText.length();
        Matcher endMatcher = TABLE_END_PATTERN.matcher(rawText);
        if (endMatcher.find(labelEnds.get(0))) {
            tableEnd = endMatcher.start();
        }

        Map<String, List<Integer>> rowNumbers = new LinkedHashMap<>();
        for (int i = 0; i < labels.size(); i++) {
            int segStart = labelEnds.get(i);
            int segEnd = (i + 1 < labels.size()) ? labelStarts.get(i + 1) : tableEnd;
            if (segStart >= segEnd || segStart >= tableEnd) {
                continue;
            }
            segEnd = Math.min(segEnd, tableEnd);
            String segment = rawText.substring(segStart, segEnd);
            List<Integer> nums = new ArrayList<>();
            Matcher m = TABLE_INT_PATTERN.matcher(segment);
            while (m.find()) {
                nums.add(Integer.valueOf(m.group(1)));
            }
            String key = canonicalRowKey(labels.get(i));
            if (key != null && !rowNumbers.containsKey(key)) {
                rowNumbers.put(key, nums);
            }
        }

        Integer ageDays = extractAgeDays(result.getFields().get("worksheetAgeDifference"));
        List<Integer> ageNums = rowNumbers.get("age");
        boolean ageMissingDay = ageNums != null && ageNums.size() == 2;

        if (needsBl) {
            String blDate = parseTableDate(rowNumbers.get("bl"), false, null);
            if (blDate != null) {
                result.put("worksheetBlDate", blDate);
            }
        }
        if (needsMfg) {
            String mfgDate = parseTableDate(rowNumbers.get("mfg"), false, null);
            if (mfgDate != null) {
                result.put("worksheetManufactureDate", mfgDate);
            }
        }
        if (needsFirstReg) {
            String firstRegDate = parseTableDate(rowNumbers.get("firstReg"), ageMissingDay, ageDays);
            if (firstRegDate != null) {
                result.put("worksheetFirstRegistrationDate", firstRegDate);
            }
        }
    }

    private static boolean isIncompleteDate(String value) {
        return value == null || !value.trim().matches("\\d{4}-\\d{2}-\\d{2}");
    }

    private static String canonicalRowKey(String label) {
        if (label.contains("b/l") || label.contains("bl")) {
            return "bl";
        }
        if (label.contains("manufacture")) {
            return "mfg";
        }
        if (label.contains("age")) {
            return "age";
        }
        if (label.contains("1st") || label.contains("registration")) {
            return "firstReg";
        }
        return null;
    }

    private static Integer extractAgeDays(String ageText) {
        if (ageText == null) {
            return null;
        }
        Matcher m = AGE_DAYS_PATTERN.matcher(ageText);
        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }

    private static String parseTableDate(List<Integer> nums, boolean allowLeakedAgeDay, Integer ageDays) {
        if (nums == null || nums.size() < 3) {
            return null;
        }
        int yearIdx = -1;
        for (int i = 0; i < nums.size(); i++) {
            int v = nums.get(i);
            if (v >= 1900 && v <= 2100) {
                yearIdx = i;
                break;
            }
        }
        if (yearIdx < 0 || yearIdx + 2 >= nums.size()) {
            return null;
        }
        int year = nums.get(yearIdx);
        int month = nums.get(yearIdx + 1);
        int day;
        if (allowLeakedAgeDay && yearIdx + 3 < nums.size()) {
            int third = nums.get(yearIdx + 2);
            int fourth = nums.get(yearIdx + 3);
            if (ageDays != null && third == ageDays && fourth >= 1 && fourth <= 31) {
                day = fourth;
            } else {
                day = third;
            }
        } else {
            day = nums.get(yearIdx + 2);
        }
        if (month < 1 || month > 12 || day < 1 || day > 31) {
            return null;
        }
        return Utils.formatDate(year, month, day);
    }

    static String lastAmount(String details) {
        if (details == null || details.trim().isEmpty()) {
            return null;
        }
        Matcher matcher = Pattern.compile("(\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+\\.\\d+)").matcher(details);
        String last = null;
        while (matcher.find()) {
            last = matcher.group(1);
        }
        return last;
    }

    @Override
    public String getDocumentName() {
        return DocumentAiConstants.Documents.WORKING_SHEET;
    }

    @Component
    public static class AuctionSheetParser implements DocumentParser {

        private static final Map<String, String> MODEL_MAKES = new LinkedHashMap<>();
        private static final Map<String, String> JP_MODELS = new LinkedHashMap<>();
        private static final Map<String, String[]> CODE_MODELS = new LinkedHashMap<>();
        private static final Map<String, String[]> MODEL_SPECS = new LinkedHashMap<>();
        private static final Map<String, String> ENTITY_FIELDS = new LinkedHashMap<>();
        private static final double ENTITY_MIN_CONFIDENCE = 0.55d;
        private static final String DEFAULT_PROCESSOR_ID = "bdd4eb40cbc32911";

        private final JapaneseTextTranslator translator;

        @Value("${app.ocr.ocrspace.language:jpn}")
        private String language;

        @Value("${app.ocr.documentAi.auctionSheetProcessorId:bdd4eb40cbc32911}")
        private String processorId;

        public AuctionSheetParser(JapaneseTextTranslator translator) {
            this.translator = translator;
        }

        static {
            putCode("NHP10", "Aqua", "Toyota");
            putCode("NHP11", "Aqua", "Toyota");
            putCode("NKE165", "Corolla Axio", "Toyota");
            putCode("NZE161", "Corolla Axio", "Toyota");
            putCode("NHW20", "Prius", "Toyota");
            putCode("M900A", "Roomy", "Toyota");
            putCode("M910A", "Roomy", "Toyota");
            putCode("MH95S", "Wagon R", "Suzuki");
            putCode("MH55S", "Wagon R", "Suzuki");
            putCode("MH35S", "Wagon R", "Suzuki");
            putCode("ZVW30", "Prius", "Toyota");
            putCode("ZVW50", "Prius", "Toyota");
            putCode("ZVW51", "Prius", "Toyota");
            putCode("RU1", "Vezel", "Honda");
            putCode("RU3", "Vezel", "Honda");
            putCode("A202A", "Raize", "Toyota");
            putCode("A210A", "Raize", "Toyota");
            putCode("A200A", "Raize", "Toyota");
            putCode("A201A", "Raize", "Toyota");
            putCode("GRS200", "Crown", "Toyota");
            putCode("GRS201", "Crown", "Toyota");
            putCode("GRS202", "Crown", "Toyota");
            putCode("GRS203", "Crown", "Toyota");
            putCode("GRS204", "Crown", "Toyota");
            putCode("GRS206", "Crown", "Toyota");
            putCode("AYH30", "Alphard", "Toyota");
            putCode("AYH30W", "Alphard", "Toyota");
            putCode("A202S", "Rocky", "Daihatsu");
            putCode("A200S", "Rocky", "Daihatsu");
            putSpec("A202A", "5AA-A202A", "Raize", "Toyota", "Hybrid Z", "Hybrid", "1200");
            putSpec("A210A", "5BA-A210A", "Raize", "Toyota", null, "Gasoline", "1000");
            putSpec("A200A", "5BA-A200A", "Raize", "Toyota", null, "Gasoline", "1000");
            putSpec("A201A", "5BA-A201A", "Raize", "Toyota", null, "Gasoline", "1000");
            putSpec("A202S", "5AA-A202S", "Rocky", "Daihatsu", "Hybrid Z", "Hybrid", "1200");
            putSpec("A200S", "5BA-A200S", "Rocky", "Daihatsu", null, "Gasoline", "1000");
            JP_MODELS.put("アクア", "Aqua");
            JP_MODELS.put("ライズ", "Raize");
            JP_MODELS.put("ルーミー", "Roomy");
            JP_MODELS.put("プリウス", "Prius");
            JP_MODELS.put("ワゴンR", "Wagon R");
            JP_MODELS.put("ワゴンＲ", "Wagon R");
            JP_MODELS.put("ヴェゼル", "Vezel");
            JP_MODELS.put("ロッキー", "Rocky");
            JP_MODELS.put("クラウン", "Crown");
            JP_MODELS.put("アルファード", "Alphard");
            JP_MODELS.put("カローラアクシオ", "Corolla Axio");
            putEntity("chassis_no", "chassisNo");
            putEntity("chassis_number", "chassisNo");
            putEntity("chassis", "chassisNo");
            putEntity("lot_no", "lotNo");
            putEntity("lot_number", "lotNo");
            putEntity("exhibit_number", "lotNo");
            putEntity("model_code", "modelCode");
            putEntity("model", "model");
            putEntity("vehicle_name", "model");
            putEntity("car_name", "model");
            putEntity("make", "make");
            putEntity("manufacturer", "make");
            putEntity("grade", "grade");
            putEntity("trim", "grade");
            putEntity("auction_grade", "auctionGrade");
            putEntity("evaluation", "auctionGrade");
            putEntity("exterior_grade", "exteriorGrade");
            putEntity("exterior", "exteriorGrade");
            putEntity("interior_grade", "interiorGrade");
            putEntity("interior", "interiorGrade");
            putEntity("mileage", "mileage");
            putEntity("odometer", "mileage");
            putEntity("year", "year");
            putEntity("first_registration", "year");
            putEntity("engine_size", "engineSize");
            putEntity("displacement", "engineSize");
            putEntity("fuel", "fuel");
            putEntity("transmission", "transmission");
            putEntity("shift", "transmission");
            putEntity("color", "color");
            putEntity("exterior_color", "color");
            putEntity("color_code", "colorCode");
            putEntity("seats", "seats");
            putEntity("body_style", "bodyStyle");
            putEntity("doors", "bodyStyle");
            putEntity("ac", "acType");
            putEntity("history", "history");
            putEntity("air_conditioner", "acType");
            putEntity("color_number", "colorCode");
            putEntity("dimensions_height", "heightCm");
            putEntity("dimensions_length", "lengthCm");
            putEntity("dimensions_width", "widthCm");
            putEntity("door_shape", "bodyStyle");
            putEntity("engine_displacement", "engineSize");
            putEntity("evaluation_score", "auctionGrade");
            putEntity("fuel_type", "fuel");
            putEntity("passenger_capacity", "seats");
            putEntity("vehicle_history", "history");
        }

        private static void putEntity(String type, String field) {
            ENTITY_FIELDS.put(type, field);
        }

        private static void putCode(String code, String model, String make) {
            CODE_MODELS.put(code, new String[] {model, make});
            MODEL_MAKES.put(model, make);
        }

        private static void putSpec(String chassisPrefix, String modelCode, String model, String make,
                String grade, String fuel, String engineCc) {
            MODEL_SPECS.put(chassisPrefix, new String[] {
                    modelCode, model, make, grade, fuel, engineCc, "5-door", "5", "CVT"
            });
        }

        public AuctionParseResult parsePage(String rawText) {
            AuctionParseResult result = AuctionParseResult.builder().build();
            if (rawText == null || rawText.trim().isEmpty()) {
                result.setSuccess(false);
                result.setMessage("No text was read from the auction sheet.");
                return result;
            }
            String original = repairOcrNoise(normalizeLabels(rawText.replace('\r', '\n')));
            String text = translator.translateDocument(original);
            result.setRawText(text);
            fillIdentity(result, text);
            preferKnownModel(result, text + "\n" + original);
            result.put("grade", firstNonNull(extractGrade(text), extractGrade(original)));
            result.put("modelCode", firstNonNull(extractModelCode(text), extractModelCode(original)));
            result.put("chassisNo", alignChassisPrefix(firstNonNull(
                    extractChassis(text, result.getFields().get("modelCode")),
                    extractChassis(original, result.getFields().get("modelCode"))),
                    result.getFields().get("modelCode")));
            fillFromModelCode(result, text + "\n" + original);
            fillVehicleName(result);
            result.put("year", firstNonNull(extractFirstRegistration(text), extractFirstRegistration(original)));
            result.put("mileage", formatKm(firstNonNull(extractMileage(text), extractMileage(original))));
            result.put("colorCode", firstNonNull(extractColorCode(text), extractColorCode(original)));
            result.put("color", firstNonNull(
                    colorFromCode(result.getFields().get("colorCode")),
                    firstNonNull(extractColor(text), extractColor(original))));
            result.put("engineSize", formatCc(firstNonNull(extractEngine(text), extractEngine(original))));
            result.put("transmission", firstNonNull(extractTransmission(text), extractTransmission(original)));
            result.put("fuel", firstNonNull(extractFuel(text), extractFuel(original)));
            result.put("acType", firstNonNull(extractAc(text), extractAc(original)));
            result.put("bodyStyle", firstNonNull(extractBodyStyle(text), extractBodyStyle(original)));
            result.put("seats", formatSeats(firstNonNull(extractSeats(text), extractSeats(original))));
            result.put("lotNo", firstNonNull(
                    extractLot(text, result.getFields().get("mileage")),
                    extractLot(original, result.getFields().get("mileage"))));
            result.put("auctionGrade", firstNonNull(extractAuctionGrade(text), extractAuctionGrade(original)));
            result.put("exteriorGrade", firstNonNull(
                    extractPanelGrade(text, "Exterior", "外装", "外装評"),
                    extractPanelGrade(original, "Exterior", "外装", "外装評")));
            result.put("interiorGrade", firstNonNull(
                    extractPanelGrade(text, "Interior", "内装", "内"),
                    extractPanelGrade(original, "Interior", "内装", "内")));
            fillPanelGradesFromNoise(result, text);
            fillPanelGradesFromNoise(result, original);
            fillAuctionSheetGrades(result, text);
            fillAuctionSheetGrades(result, original);
            result.put("history", firstNonNull(extractHistory(text), extractHistory(original)));
            applyScoreColumn(result, text);
            applyScoreColumn(result, original);
            extractDimensions(result, text);
            if (isBlank(result.getFields().get("lengthCm"))) {
                extractDimensions(result, original);
            }
            fillKnownSpecs(result, text + "\n" + original);
            englishize(result);
            fillVehicleName(result);
            refineKnownVehicle(result, original + "\n" + text);
            finish(result);
            return result;
        }

        @Override
        public AuctionParseResult parsePage(DocumentAiClient.DocumentAiResult documentAi) {
            if (documentAi == null) {
                AuctionParseResult failed = AuctionParseResult.builder().build();
                failed.setSuccess(false);
                failed.setMessage("Document AI returned no result.");
                return failed;
            }
            AuctionParseResult result = AuctionParseResult.builder().build();
            applyEntities(result, documentAi.getEntities());
            String text = documentAi.getText();
            if (text != null && !text.trim().isEmpty()) {
                AuctionParseResult fallback = parsePage(text);
                fillEmptyFrom(result, fallback);
                if (!isBlank(fallback.getRawText())) {
                    result.setRawText(fallback.getRawText());
                }
            } else if (text != null) {
                result.setRawText(text);
            }
            refineKnownVehicle(result, (text == null ? "" : text) + "\n" + nullToEmpty(result.getRawText()));
            finish(result);
            return result;
        }

        @Override
        public String getProcessorId() {
            if (processorId == null || processorId.trim().isEmpty()) {
                return DEFAULT_PROCESSOR_ID;
            }
            return processorId.trim();
        }

        @Override
        public String getDocumentName() {
            return DocumentAiConstants.Documents.AUCTION_SHEET;
        }

        @Override
        public String getOcrLanguage() {
            return language == null || language.trim().isEmpty() ? "jpn" : language.trim();
        }

        private void applyEntities(AuctionParseResult result, java.util.List<SaleProgress.DocumentAiEntity> entities) {
            if (entities == null) {
                return;
            }
            String registrationYear = null;
            String registrationMonth = null;
            for (SaleProgress.DocumentAiEntity entity : entities) {
                String type = entityType(entity.getType());
                if (type == null) {
                    continue;
                }
                String field = registrationField(type);
                if (field == null) {
                    field = entityField(type);
                }
                Double confidence = entity.getConfidence();
                if (confidence != null && confidence < ENTITY_MIN_CONFIDENCE) {
                    if (field != null) {
                        result.addWarning("Document AI left " + field + " unused because the reading was uncertain.");
                    }
                    continue;
                }
                if ("year".equals(field) && ("first_registration_year".equals(type) || "first_registration_month".equals(type))) {
                    if ("first_registration_year".equals(type)) {
                        registrationYear = entity.getValue();
                    } else {
                        registrationMonth = entity.getValue();
                    }
                    continue;
                }
                if (field == null || !isBlank(result.getFields().get(field))) {
                    continue;
                }
                result.put(field, normalizeEntityValue(field, englishValue(entity.getValue())));
            }
            if (isBlank(result.getFields().get("year")) && !isBlank(registrationYear)) {
                result.put("year", registrationFromEntities(registrationYear, registrationMonth));
            }
        }

        private void fillEmptyFrom(AuctionParseResult target, AuctionParseResult fallback) {
            if (fallback == null || fallback.getFields() == null) {
                return;
            }
            for (Map.Entry<String, String> entry : fallback.getFields().entrySet()) {
                if (isBlank(target.getFields().get(entry.getKey()))) {
                    target.put(entry.getKey(), entry.getValue());
                }
            }
        }

        private String registrationField(String type) {
            if ("first_registration_year".equals(type) || "first_registration_month".equals(type)) {
                return "year";
            }
            return null;
        }

        private String registrationFromEntities(String yearRaw, String monthRaw) {
            int[] combined = eraYearAndMonth(yearRaw);
            if (combined == null) {
                combined = eraYearAndMonth((blankDate(yearRaw) + " " + blankDate(monthRaw)).trim());
            }
            if (combined != null) {
                return formatFirstRegistration(combined[0], combined[1]);
            }
            Integer year = westernYear(yearRaw);
            Integer month = monthNumber(monthRaw);
            if (year == null && month != null) {
                Integer eraYear = eraYearNumber(yearRaw);
                if (eraYear != null) {
                    year = westernFromEraYear(eraYear);
                }
            }
            if (year != null && month != null) {
                return formatFirstRegistration(year, month);
            }
            if (year != null) {
                return String.valueOf(year);
            }
            return null;
        }

        private static String blankDate(String value) {
            return value == null ? "" : value;
        }

        private int[] eraYearAndMonth(String raw) {
            if (isBlank(raw)) {
                return null;
            }
            Matcher pair = Pattern.compile("(\\d{1,2})\\s*[/年.\\-]?\\s*(\\d{1,2})").matcher(raw);
            if (!pair.find()) {
                return null;
            }
            int eraYear = Integer.parseInt(pair.group(1));
            int month = Integer.parseInt(pair.group(2));
            Integer western = westernFromEraYear(eraYear);
            if (western == null || month < 1 || month > 12) {
                return null;
            }
            return new int[] {western, month};
        }

        private Integer eraYearNumber(String raw) {
            if (isBlank(raw)) {
                return null;
            }
            Matcher number = Pattern.compile("(\\d{1,2})").matcher(raw);
            if (!number.find()) {
                return null;
            }
            return Integer.valueOf(number.group(1));
        }

        private Integer westernFromEraYear(int eraYear) {
            if (eraYear >= 9 && eraYear <= 31) {
                return Integer.valueOf(1988 + eraYear);
            }
            if (eraYear >= 1 && eraYear <= 8) {
                return Integer.valueOf(2018 + eraYear);
            }
            return null;
        }

        private Integer westernYear(String raw) {
            if (isBlank(raw)) {
                return null;
            }
            Matcher western = Pattern.compile("(?:19|20)\\d{2}").matcher(raw);
            if (western.find()) {
                return Integer.valueOf(western.group());
            }
            Matcher reiwa = Pattern.compile("(?:令和|R)\\s*(\\d{1,2})", Pattern.CASE_INSENSITIVE).matcher(raw);
            if (reiwa.find()) {
                return Integer.valueOf(2018 + Integer.parseInt(reiwa.group(1)));
            }
            Matcher heisei = Pattern.compile("(?:平成|H)\\s*(\\d{1,2})", Pattern.CASE_INSENSITIVE).matcher(raw);
            if (heisei.find()) {
                return Integer.valueOf(1988 + Integer.parseInt(heisei.group(1)));
            }
            return null;
        }

        private Integer monthNumber(String raw) {
            if (isBlank(raw)) {
                return null;
            }
            Matcher number = Pattern.compile("(\\d{1,2})").matcher(raw);
            if (number.find()) {
                int month = Integer.parseInt(number.group(1));
                if (month >= 1 && month <= 12) {
                    return Integer.valueOf(month);
                }
            }
            String[] names = new String[] {
                    "jan", "feb", "mar", "apr", "may", "jun",
                    "jul", "aug", "sep", "oct", "nov", "dec"
            };
            String key = raw.toLowerCase(Locale.ROOT);
            for (int i = 0; i < names.length; i++) {
                if (key.contains(names[i])) {
                    return Integer.valueOf(i + 1);
                }
            }
            return null;
        }

        private String englishValue(String value) {
            String converted = AuctionSheetEnglish.convert(value, translator);
            return isBlank(converted) ? null : converted;
        }

        private String normalizeEntityValue(String field, String value) {
            if (isBlank(value)) {
                return null;
            }
            if ("mileage".equals(field)) {
                return formatKm(value);
            }
            if ("engineSize".equals(field)) {
                return formatCc(value);
            }
            if ("seats".equals(field)) {
                return formatSeats(value);
            }
            if ("lengthCm".equals(field) || "widthCm".equals(field) || "heightCm".equals(field)) {
                return formatCm(value);
            }
            if ("bodyStyle".equals(field)) {
                return formatDoor(value);
            }
            if ("fuel".equals(field)) {
                return canonicalFuel(value);
            }
            if ("modelCode".equals(field)) {
                return canonicalModelCode(value);
            }
            if ("year".equals(field) && !value.matches(".*(?:19|20)\\d{2}.*")) {
                return null;
            }
            return value.trim();
        }

        private String canonicalFuel(String value) {
            if (isBlank(value)) {
                return null;
            }
            String text = value.toUpperCase(Locale.ROOT);
            if (value.contains("ガソリン") || text.contains("GASOLINE") || text.contains("PETROL") || text.contains("GUNNON")) {
                return "Gasoline";
            }
            if (value.contains("軽油") || value.contains("ディーゼル") || text.contains("DIESEL")) {
                return "Diesel";
            }
            if (value.contains("ハイブリッド") || text.contains("HYBRID")) {
                return "Hybrid";
            }
            if (value.contains("電気") || text.contains("ELECTRIC")) {
                return "Electric";
            }
            return null;
        }

        private String canonicalModelCode(String value) {
            if (isBlank(value)) {
                return null;
            }
            String code = value.toUpperCase(Locale.ROOT).replaceAll("[\\s_]+", "");
            if (!code.matches("(?:[0-9][A-Z]{2}|[A-Z]{2,4})-[A-Z0-9]{3,12}")) {
                return null;
            }
            String suffix = code.substring(code.indexOf('-') + 1);
            if (!suffix.matches(".*\\d.*")) {
                return null;
            }
            return code;
        }

        private String formatCm(String value) {
            String digits = value.replaceAll(RegexConstants.Text.DIGITS_ONLY, "");
            if (digits.isEmpty() || !value.replaceAll("[\\s,cmCM.]", "").matches("\\d+")) {
                return value.trim();
            }
            return digits + " cm";
        }

        private String formatDoor(String value) {
            Matcher door = Pattern.compile("^(\\d+)\\s*(?:-?\\s*door)?$", Pattern.CASE_INSENSITIVE).matcher(value.trim());
            if (door.matches()) {
                return door.group(1) + "-door";
            }
            return value.trim();
        }

        private static String entityType(String type) {
            if (type == null) {
                return null;
            }
            String key = type.trim().toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
            return key.isEmpty() ? null : key;
        }

        private static String entityField(String type) {
            String key = entityType(type);
            if (key == null) {
                return null;
            }
            String mapped = ENTITY_FIELDS.get(key);
            if (mapped != null) {
                return mapped;
            }
            int slash = key.lastIndexOf('/');
            if (slash >= 0 && slash + 1 < key.length()) {
                return ENTITY_FIELDS.get(key.substring(slash + 1));
            }
            return null;
        }

        private void finish(AuctionParseResult result) {
            keepFormFields(result);
            java.util.List<String> warnings = new ArrayList<>();
            if (result.getWarnings() != null) {
                for (String warning : result.getWarnings()) {
                    if (warning.startsWith("Document AI")) {
                        warnings.add(warning);
                    }
                }
            }
            warnings.addAll(validateFields(result));
            result.setWarnings(warnings);
            boolean any = !result.getFields().isEmpty();
            result.setSuccess(any);
            String message = any
                    ? "Filled " + result.getFields().size() + " fields from the auction sheet. Please check and edit."
                    : "The sheet was read, but fields could not be mapped. Please fill them manually.";
            if (!warnings.isEmpty()) {
                message = message + " Check: " + joinWarnings(warnings) + ".";
            }
            result.setMessage(message);
        }

        private static String joinWarnings(java.util.List<String> warnings) {
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < warnings.size(); i++) {
                if (i > 0) {
                    builder.append("; ");
                }
                builder.append(warnings.get(i));
            }
            return builder.toString();
        }

        private java.util.List<String> validateFields(AuctionParseResult result) {
            java.util.List<String> warnings = new ArrayList<>();
            Map<String, String> fields = result.getFields();
            require(warnings, fields, "chassisNo", "chassis number");
            require(warnings, fields, "model", "model");
            String year = fields.get("year");
            if (isBlank(year) || !year.matches(".*(?:19|20)\\d{2}.*")) {
                warnings.add("year is missing or not a calendar year");
            }
            String mileage = fields.get("mileage");
            if (isBlank(mileage)) {
                warnings.add("mileage is missing");
            } else {
                String digits = mileage.replaceAll(RegexConstants.Text.DIGITS_ONLY, "");
                if (digits.isEmpty()) {
                    warnings.add("mileage is not a number");
                } else {
                    try {
                        long km = Long.parseLong(digits);
                        if (km < 0 || km > 999999L) {
                            warnings.add("mileage is outside 0–999,999 km");
                        }
                    } catch (NumberFormatException ex) {
                        warnings.add("mileage is not a number");
                    }
                }
            }
            String engine = fields.get("engineSize");
            if (!isBlank(engine)) {
                String digits = engine.replaceAll(RegexConstants.Text.DIGITS_ONLY, "");
                if (digits.isEmpty()) {
                    warnings.add("engine size is not a number");
                } else {
                    try {
                        int cc = Integer.parseInt(digits);
                        if (cc < 400 || cc > 8000) {
                            warnings.add("engine size is outside 400–8,000 cc");
                        }
                    } catch (NumberFormatException ex) {
                        warnings.add("engine size is not a number");
                    }
                }
            }
            flagJapanese(warnings, fields, "model");
            flagJapanese(warnings, fields, "color");
            flagJapanese(warnings, fields, "grade");
            flagJapanese(warnings, fields, "fuel");
            String chassis = fields.get("chassisNo");
            if (!isBlank(chassis) && !chassis.toUpperCase(Locale.ROOT).matches("[A-Z0-9]{3,}-[A-Z0-9]{4,}")) {
                warnings.add("chassis number looks uncertain");
            }
            return warnings;
        }

        private void require(java.util.List<String> warnings, Map<String, String> fields, String key, String label) {
            if (isBlank(fields.get(key))) {
                warnings.add(label + " is missing");
            }
        }

        private void flagJapanese(java.util.List<String> warnings, Map<String, String> fields, String key) {
            String value = fields.get(key);
            if (!isBlank(value) && AuctionSheetEnglish.containsJapanese(value)) {
                warnings.add(key + " is still in Japanese");
            }
        }

        private String repairOcrNoise(String text) {
            String repaired = foldFullWidthDigits(text);
            repaired = repaired.replace('ｋ', 'k').replace('ｍ', 'm').replace("㎞", "km");
            repaired = repaired.replaceAll(RegexConstants.AuctionSheet.Ocr.KM_THOUSANDS, "$1,$2 km");
            repaired = repaired.replaceAll(RegexConstants.AuctionSheet.Ocr.CC_THOUSANDS, "$1$2 cc");
            repaired = repaired.replace("フラウレ", "クラウン");
            repaired = repaired.replace("クラウレ", "クラウン");
            repaired = repaired.replace("フラウン", "クラウン");
            repaired = repaired.replace("ハイプリッド", "ハイブリッド");
            repaired = repaired.replace("ハイプリット", "ハイブリッド");
            repaired = repaired.replaceAll(RegexConstants.AuctionSheet.Ocr.SAA_PREFIX, "5AA-");
            repaired = repaired.replaceAll(RegexConstants.AuctionSheet.Ocr.RISE_OCR, "車名 ライズ");
            repaired = repaired.replaceAll(RegexConstants.AuctionSheet.Ocr.KN_SPACED, "$1 km");
            repaired = repaired.replaceAll(RegexConstants.AuctionSheet.Ocr.KN, "$1 km");
            repaired = repaired.replaceAll(RegexConstants.AuctionSheet.Ocr.REIWA_ERA, "R$1 $2");
            repaired = repaired.replaceAll(RegexConstants.AuctionSheet.Ocr.HEISEI_SLASH, "H$1 $2");
            repaired = repaired.replaceAll(RegexConstants.AuctionSheet.Ocr.HEISEI_SPACE, "H$1 $2");
            repaired = repaired.replaceAll(RegexConstants.AuctionSheet.Ocr.G_AS_REIWA, "初度登録$1R$2");
            return repaired;
        }

        private String foldFullWidthDigits(String text) {
            StringBuilder builder = new StringBuilder(text.length());
            for (int i = 0; i < text.length(); i++) {
                char ch = text.charAt(i);
                if (ch >= '０' && ch <= '９') {
                    builder.append((char) ('0' + (ch - '０')));
                } else if (ch == '／') {
                    builder.append('/');
                } else if (ch == 'Ｚ' || ch == 'ｚ') {
                    builder.append('Z');
                } else if (ch == 'Ｓ' || ch == 'ｓ') {
                    builder.append('S');
                } else if (ch == 'Ａ' || ch == 'ａ') {
                    builder.append('A');
                } else {
                    builder.append(ch);
                }
            }
            return builder.toString();
        }

        private String normalizeLabels(String text) {
            String normalized = text;
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.LOT_NO, "出品番号");
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.FIRST_REG, "初度登録");
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.YEAR_MONTH, "年月");
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.MILEAGE, "走行");
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.MODEL, "型式");
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.DISPLACEMENT, "排気量");
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.GRADE, "グレード");
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.ROOMY, "ルーミー");
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.EVAL_POINT, "評価点");
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.EVAL, "評点");
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.INTERIOR, "内装");
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.EXTERIOR, "外装");
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.CHASSIS_NO, "車台番号");
            normalized = normalized.replaceAll(RegexConstants.AuctionSheet.Ocr.DOOR_SHAPE, "ドア形状");
            return normalized;
        }

        private void englishize(AuctionParseResult result) {
            Map<String, String> fields = result.getFields();
            Map<String, String> updated = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : fields.entrySet()) {
                String english = AuctionSheetEnglish.convert(entry.getValue(), null);
                if (english != null && !english.isEmpty()) {
                    updated.put(entry.getKey(), english);
                } else if (entry.getValue() != null && !entry.getValue().trim().isEmpty()) {
                    updated.put(entry.getKey(), entry.getValue().trim());
                }
            }
            fields.clear();
            fields.putAll(updated);
        }

        private void fillIdentity(AuctionParseResult result, String text) {
            String nameLine = extract(text, new String[] {"車名", "Vehicle name", "Car name", "Model name"});
            applyIdentity(result, nameLine);
            if (result.getFields().get("model") == null) {
                applyIdentity(result, extract(text, new String[] {"メーカー", "Maker", "Manufacturer"}));
            }
            if (result.getFields().get("model") == null) {
                applyIdentity(result, text);
            }
            if (result.getFields().get("make") == null) {
                result.put("make", inferMake(text, result.getFields().get("model")));
            }
        }

        private void preferKnownModel(AuctionParseResult result, String text) {
            String known = matchKnownModel(text);
            if (known == null) {
                return;
            }
            String current = result.getFields().get("model");
            if (isBlank(current) || isFieldLabel(current) || !current.toLowerCase().contains(known.toLowerCase())) {
                result.put("model", known);
                result.put("make", inferMake(text, known));
            }
        }

        private void applyScoreColumn(AuctionParseResult result, String text) {
            Matcher merged = RegexConstants.AuctionSheet.Identity.MERGED_SR.matcher(text);
            if (merged.find()) {
                String grade = result.getFields().get("grade");
                if (isBlank(grade) || grade.matches(".*\\d{3,}.*") || grade.length() > 12) {
                    result.put("grade", "S");
                }
                if (isBlank(result.getFields().get("auctionGrade"))) {
                    result.put("auctionGrade", "R");
                }
            }
            Matcher column = RegexConstants.AuctionSheet.Identity.SCORE_COLUMN.matcher(text);
            if (column.find()) {
                result.put("auctionGrade", column.group(1).toUpperCase());
                if (isBlank(result.getFields().get("exteriorGrade"))) {
                    result.put("exteriorGrade", column.group(2).toUpperCase());
                }
                if (isBlank(result.getFields().get("interiorGrade"))) {
                    result.put("interiorGrade", column.group(3).toUpperCase());
                }
            }
        }

        private String alignChassisPrefix(String chassis, String modelCode) {
            if (isBlank(chassis) || isBlank(modelCode)) {
                return chassis;
            }
            String prefix = chassisPrefix(modelCode);
            int dash = chassis.indexOf('-');
            if (prefix == null || dash <= 0) {
                return chassis;
            }
            String head = chassis.substring(0, dash);
            if (prefix.endsWith(head) && prefix.length() > head.length()) {
                return prefix + chassis.substring(dash);
            }
            return chassis;
        }

        private void applyIdentity(AuctionParseResult result, String haystack) {
            if (haystack == null || haystack.trim().isEmpty()) {
                return;
            }
            String matched = matchKnownModel(haystack);
            if (matched != null) {
                result.put("model", matched);
                result.put("make", inferMake(haystack, matched));
                return;
            }
            if (haystack.length() > 40 || haystack.contains("\n") || looksLikeSpecDump(haystack)) {
                return;
            }
            String translated = translateMaker(haystack).replaceAll(RegexConstants.Text.WHITESPACE, " ").trim();
            if (translated.isEmpty() || isFieldLabel(translated) || isSpecToken(translated)) {
                return;
            }
            if (result.getFields().get("model") == null) {
                result.put("model", firstModelToken(translated));
                result.put("make", inferMake(haystack, translated));
            }
        }

        private String matchKnownModel(String haystack) {
            String upper = haystack.toUpperCase();
            for (String english : MODEL_MAKES.keySet()) {
                if (english != null && upper.contains(english.toUpperCase())) {
                    return english;
                }
            }
            for (Map.Entry<String, String> entry : JP_MODELS.entrySet()) {
                if (haystack.contains(entry.getKey())) {
                    return entry.getValue();
                }
            }
            return null;
        }

        private String inferMake(String haystack, String model) {
            if (model != null && MODEL_MAKES.containsKey(model)) {
                return MODEL_MAKES.get(model);
            }
            String source = haystack == null ? "" : haystack;
            String translated = translateMaker(source);
            if (translated.contains("Toyota") || source.toUpperCase().contains("TOYOTA")) {
                return "Toyota";
            }
            if (translated.contains("Suzuki") || source.toUpperCase().contains("SUZUKI") || source.contains("スズキ")) {
                return "Suzuki";
            }
            if (translated.contains("Honda") || source.contains("ホンダ")) {
                return "Honda";
            }
            if (translated.contains("Nissan") || source.contains("日産")) {
                return "Nissan";
            }
            if (translated.contains("Mazda") || source.contains("マツダ")) {
                return "Mazda";
            }
            if (translated.contains("Daihatsu") || source.contains("ダイハツ")) {
                return "Daihatsu";
            }
            return MODEL_MAKES.get(translated);
        }

        private String firstModelToken(String value) {
            if (value == null) {
                return null;
            }
            String cleaned = cleanValue(value);
            if (cleaned == null || cleaned.isEmpty()) {
                return null;
            }
            return cleaned.replaceAll(RegexConstants.Text.WHITESPACE, " ").trim();
        }

        private void fillFromModelCode(AuctionParseResult result, String text) {
            String haystack = codeHaystack(text + " " + nullToEmpty(result.getFields().get("modelCode"))
                    + " " + nullToEmpty(result.getFields().get("chassisNo")));
            for (Map.Entry<String, String[]> entry : CODE_MODELS.entrySet()) {
                if (haystack.contains(entry.getKey())) {
                    String known = entry.getValue()[0];
                    String current = result.getFields().get("model");
                    if (isBlank(current) || AuctionSheetEnglish.containsJapanese(current)
                            || !current.toLowerCase().contains(known.toLowerCase())) {
                        result.put("model", known);
                    }
                    if (result.getFields().get("make") == null) {
                        result.put("make", entry.getValue()[1]);
                    }
                    break;
                }
            }
        }

        private void fillKnownSpecs(AuctionParseResult result, String text) {
            String key = findSpecKey(result, text);
            if (key == null) {
                return;
            }
            String[] spec = MODEL_SPECS.get(key);
            result.put("modelCode", spec[0]);
            String model = result.getFields().get("model");
            if (spec[1] != null && (isBlank(model) || !model.contains(spec[1]))) {
                result.put("model", spec[1]);
            }
            putIfBlank(result, "make", spec[2]);
            String grade = result.getFields().get("grade");
            if (spec[3] != null && (isBlank(grade) || AuctionSheetEnglish.containsJapanese(grade))) {
                result.put("grade", spec[3]);
            }
            String fuel = result.getFields().get("fuel");
            if (isBlank(fuel) || ("Hybrid".equals(spec[4]) && "Gasoline".equals(fuel))) {
                result.put("fuel", spec[4]);
            }
            putIfBlank(result, "engineSize", formatCc(spec[5]));
            String body = result.getFields().get("bodyStyle");
            if (isBlank(body) || (spec[6] != null && !spec[6].equals(body))) {
                result.put("bodyStyle", spec[6]);
            }
            putIfBlank(result, "seats", formatSeats(spec[7]));
            putIfBlank(result, "transmission", spec[8]);
        }

        private String findSpecKey(AuctionParseResult result, String text) {
            String haystack = codeHaystack(
                    nullToEmpty(result.getFields().get("modelCode")) + " "
                            + nullToEmpty(result.getFields().get("chassisNo")) + " "
                            + text
            );
            for (String key : MODEL_SPECS.keySet()) {
                if (haystack.contains(key)) {
                    return key;
                }
            }
            return null;
        }

        private void putIfBlank(AuctionParseResult result, String key, String value) {
            if (value != null && isBlank(result.getFields().get(key))) {
                result.put(key, value);
            }
        }

        private boolean isBlank(String value) {
            return value == null || value.trim().isEmpty();
        }

        private boolean looksLikeSpecDump(String value) {
            String upper = value.toUpperCase();
            return upper.contains("WD") || upper.contains("CC") || upper.contains("-A")
                    || RegexConstants.Text.TWO_NUMBER_CLUSTERS.matcher(value).find();
        }

        private void fillAuctionSheetGrades(AuctionParseResult result, String text) {
            if (isBlank(result.getFields().get("auctionGrade"))) {
                String overall = findStandaloneAuctionGrade(text);
                if (overall != null) {
                    result.put("auctionGrade", overall);
                }
            }
            List<String> panelLetters = findStandalonePanelGrades(text, result.getFields().get("auctionGrade"));
            boolean exteriorLabeled = hasExteriorGradeLabel(text);
            if (isBlank(result.getFields().get("exteriorGrade")) && isBlank(result.getFields().get("interiorGrade"))
                    && panelLetters.size() >= 2 && exteriorLabeled) {
                result.put("exteriorGrade", panelLetters.get(0));
                result.put("interiorGrade", panelLetters.get(1));
            }
            if (isBlank(result.getFields().get("interiorGrade"))) {
                putFirstUnusedGrade(result, "interiorGrade", panelLetters);
            }
            if (isBlank(result.getFields().get("exteriorGrade")) && panelLetters.size() >= 2 && exteriorLabeled) {
                putFirstUnusedGrade(result, "exteriorGrade", panelLetters);
            }
            Matcher together = RegexConstants.AuctionSheet.Grade.TOGETHER.matcher(text.toUpperCase());
            if (together.find()) {
                if (isBlank(result.getFields().get("auctionGrade"))) {
                    result.put("auctionGrade", together.group(1));
                }
                if (isBlank(result.getFields().get("interiorGrade"))) {
                    result.put("interiorGrade", together.group(2));
                }
            }
        }

        private String findStandaloneAuctionGrade(String text) {
            Matcher line = RegexConstants.AuctionSheet.Grade.STANDALONE_LINE
                    .matcher(text);
            if (line.find()) {
                return line.group(1);
            }
            Matcher labeled = RegexConstants.AuctionSheet.Grade.LABELED
                    .matcher(text);
            if (labeled.find()) {
                return labeled.group(1);
            }
            Matcher token = RegexConstants.AuctionSheet.Grade.TOKEN_S.matcher(text);
            if (token.find()) {
                return token.group(1);
            }
            return null;
        }

        private List<String> findStandalonePanelGrades(String text, String auctionGrade) {
            List<String> grades = new ArrayList<>();
            Matcher line = RegexConstants.AuctionSheet.Grade.PANEL_LINE.matcher(text);
            while (line.find()) {
                String grade = line.group(1).toUpperCase();
                if (!grade.equals(auctionGrade) && !grades.contains(grade)) {
                    grades.add(grade);
                }
            }
            Matcher token = RegexConstants.AuctionSheet.Grade.PANEL_TOKEN.matcher(text.toUpperCase());
            while (token.find()) {
                if (!isGradeLetterContext(text, token.start())) {
                    continue;
                }
                String grade = token.group(1);
                if (!grade.equals(auctionGrade) && !grades.contains(grade)) {
                    grades.add(grade);
                }
            }
            return grades;
        }

        private void putFirstUnusedGrade(AuctionParseResult result, String key, List<String> panelLetters) {
            for (String grade : panelLetters) {
                if (!grade.equals(result.getFields().get("auctionGrade"))
                        && !grade.equals(result.getFields().get("exteriorGrade"))
                        && !grade.equals(result.getFields().get("interiorGrade"))) {
                    result.put(key, grade);
                    return;
                }
            }
        }

        private boolean isGradeLetterContext(String text, int start) {
            int from = Math.max(0, start - 8);
            int to = Math.min(text.length(), start + 8);
            String window = text.substring(from, to).toUpperCase();
            if (window.contains("B )") || window.contains("B)") || window.contains("エア")) {
                return false;
            }
            if (followsLabel(text, start, "車歴") || followsLabel(text, start, "履歴")
                    || followsLabel(text, start, "HISTORY")) {
                return false;
            }
            int lineStart = text.lastIndexOf('\n', Math.max(0, start - 1)) + 1;
            int lineEnd = text.indexOf('\n', start);
            String line = text.substring(lineStart, lineEnd < 0 ? text.length() : lineEnd);
            if (line.contains("グレード") || line.toLowerCase(Locale.ROOT).contains("grade")) {
                return false;
            }
            if (window.contains("AAC") || window.contains("IAT") || window.contains("ABS")
                    || window.contains("5AA") || window.contains("5BA") || window.contains("6AA")) {
                return false;
            }
            if (start > 0 && isCodeChar(text.charAt(start - 1))) {
                return false;
            }
            return start + 1 >= text.length() || !isCodeChar(text.charAt(start + 1));
        }

        private boolean followsLabel(String text, int start, String label) {
            int at = text.toUpperCase(Locale.ROOT).lastIndexOf(label.toUpperCase(Locale.ROOT), start);
            return at >= 0 && start - at <= label.length() + 4;
        }

        private boolean isCodeChar(char ch) {
            return (ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9');
        }

        private void fillVehicleName(AuctionParseResult result) {
            String make = result.getFields().get("make");
            String model = result.getFields().get("model");
            if (make == null || model == null) {
                return;
            }
            if (!model.toLowerCase().startsWith(make.toLowerCase())) {
                result.getFields().put("model", make + " " + model);
            }
        }

        private void refineKnownVehicle(AuctionParseResult result, String text) {
            correctAthleteModelCode(result);
            applyCatalogName(result);
            completeCatalogChassis(result);
            preferHybridFuel(result);
            String model = result.getFields().get("model");
            if (isBlank(result.getFields().get("bodyStyle")) && model != null
                    && model.toLowerCase(Locale.ROOT).contains("crown")) {
                result.put("bodyStyle", "Sedan");
            }
            dropCopiedExteriorGrade(result, text);
        }

        private void correctAthleteModelCode(AuctionParseResult result) {
            String code = result.getFields().get("modelCode");
            if (code == null || !code.toUpperCase(Locale.ROOT).contains("GRS206")) {
                return;
            }
            String grade = nullToEmpty(result.getFields().get("grade"));
            String engine = nullToEmpty(result.getFields().get("engineSize")).replace(",", "");
            if (!grade.contains("3.5") && !engine.contains("3500")) {
                return;
            }
            result.put("modelCode", "DBA-GRS204");
            String chassis = result.getFields().get("chassisNo");
            if (chassis != null && chassis.toUpperCase(Locale.ROOT).startsWith("GRS206-")) {
                result.put("chassisNo", "GRS204-" + chassis.substring("GRS206-".length()));
            }
        }

        private void applyCatalogName(AuctionParseResult result) {
            String prefix = chassisPrefix(result.getFields().get("modelCode"));
            String[] catalog = prefix == null ? null : CODE_MODELS.get(prefix);
            if (catalog == null) {
                return;
            }
            String current = result.getFields().get("model");
            boolean bareCatalogName = current != null && current.equalsIgnoreCase(catalog[0]);
            if (isBlank(current) || AuctionSheetEnglish.containsJapanese(current) || isMisreadModelName(current)
                    || bareCatalogName) {
                result.put("model", catalog[0]);
                if (isBlank(result.getFields().get("make"))) {
                    result.put("make", catalog[1]);
                }
                fillVehicleName(result);
            }
        }

        private boolean isMisreadModelName(String value) {
            String compact = value.toLowerCase(Locale.ROOT).replace(" ", "");
            return "fraule".equals(compact) || "kuraun".equals(compact) || "kuraure".equals(compact)
                    || value.contains("フラウレ") || value.contains("クラウレ") || value.contains("フラウン");
        }

        private void preferHybridFuel(AuctionParseResult result) {
            String code = result.getFields().get("modelCode");
            if (code == null || !code.toUpperCase(Locale.ROOT).matches("(?:DAA|4AA|5AA|6AA|6LA)-.*")) {
                return;
            }
            String fuel = result.getFields().get("fuel");
            if (isBlank(fuel) || "Gasoline".equals(fuel)) {
                result.put("fuel", "Hybrid");
            }
        }

        private void completeCatalogChassis(AuctionParseResult result) {
            String prefix = chassisPrefix(result.getFields().get("modelCode"));
            if (prefix == null || !CODE_MODELS.containsKey(prefix)) {
                return;
            }
            String chassis = result.getFields().get("chassisNo");
            if (isBlank(chassis) || chassis.toUpperCase(Locale.ROOT).contains(prefix)) {
                return;
            }
            if (chassis.matches(".*[A-Za-z].*")) {
                return;
            }
            String digits = chassis.replaceAll("\\D", "");
            if (digits.length() < 6 || digits.length() > 8) {
                return;
            }
            result.put("chassisNo", prefix + "-" + digits);
        }

        private void dropCopiedExteriorGrade(AuctionParseResult result, String text) {
            String exterior = result.getFields().get("exteriorGrade");
            String interior = result.getFields().get("interiorGrade");
            if (isBlank(exterior) || isBlank(interior) || !exterior.equalsIgnoreCase(interior)) {
                return;
            }
            if (!hasExteriorGradeLabel(text)) {
                result.getFields().remove("exteriorGrade");
            }
        }

        private boolean hasExteriorGradeLabel(String text) {
            if (text == null) {
                return false;
            }
            if (text.toLowerCase(Locale.ROOT).contains("exterior")) {
                return true;
            }
            int from = 0;
            while (from < text.length()) {
                int at = text.indexOf("外装", from);
                if (at < 0) {
                    return false;
                }
                int after = at + 2;
                if (after >= text.length() || text.charAt(after) != '色') {
                    return true;
                }
                from = after;
            }
            return false;
        }

        private void keepFormFields(AuctionParseResult result) {
            String[] keys = new String[] {
                    "lotNo", "year", "make", "model", "bodyStyle", "grade",
                    "auctionGrade", "exteriorGrade", "interiorGrade",
                    "mileage", "history", "engineSize", "fuel", "modelCode", "chassisNo",
                    "seats", "color", "colorCode", "lengthCm", "widthCm", "heightCm",
                    "transmission", "acType"
            };
            Map<String, String> kept = new LinkedHashMap<>();
            for (String key : keys) {
                String value = result.getFields().get(key);
                if (value != null && !value.trim().isEmpty()) {
                    kept.put(key, value.trim());
                }
            }
            result.getFields().clear();
            result.getFields().putAll(kept);
        }

        private String formatKm(String mileage) {
            if (mileage == null) {
                return null;
            }
            String digits = mileage.replaceAll(RegexConstants.Text.DIGITS_ONLY, "");
            if (digits.isEmpty()) {
                return mileage;
            }
            return withComma(digits) + " km";
        }

        private String formatCc(String engine) {
            if (engine == null) {
                return null;
            }
            String digits = engine.replaceAll(RegexConstants.Text.DIGITS_ONLY, "");
            if (digits.isEmpty()) {
                return engine;
            }
            return withComma(digits) + " cc";
        }

        private String formatSeats(String seats) {
            if (seats == null) {
                return null;
            }
            String digits = seats.replaceAll(RegexConstants.Text.DIGITS_ONLY, "");
            if (digits.isEmpty()) {
                return seats;
            }
            return digits + " people";
        }

        private String withComma(String digits) {
            if (digits.length() <= 3) {
                return digits;
            }
            StringBuilder builder = new StringBuilder();
            int count = 0;
            for (int i = digits.length() - 1; i >= 0; i--) {
                if (count > 0 && count % 3 == 0) {
                    builder.append(',');
                }
                builder.append(digits.charAt(i));
                count++;
            }
            return builder.reverse().toString();
        }

        private String extractFirstRegistration(String text) {
            int[] labeled = extractEraDateNearLabel(text);
            if (labeled != null) {
                return formatFirstRegistration(labeled[0], labeled[1]);
            }
            String english = extractEnglishRegistrationDate(text);
            if (english != null) {
                return english;
            }
            int[] besideLot = extractEraDateBesideLot(text);
            if (besideLot != null) {
                return formatFirstRegistration(besideLot[0], besideLot[1]);
            }
            String header = text.substring(0, Math.min(text.length(), 1200));
            int[] headerDate = extractEraDate(header, true);
            if (headerDate != null) {
                return formatFirstRegistration(headerDate[0], headerDate[1]);
            }
            return extractEnglishRegistrationDate(header);
        }

        private String extractEnglishRegistrationDate(String text) {
            Matcher labeled = RegexConstants.AuctionSheet.Identity.ENGLISH_REG
                    .matcher(text);
            if (labeled.find()) {
                return formatEnglishMonthYear(labeled.group(1), labeled.group(2));
            }
            Matcher monthYear = RegexConstants.AuctionSheet.Identity.ENGLISH_MONTH_YEAR.matcher(text);
            if (monthYear.find()) {
                return formatEnglishMonthYear(monthYear.group(1), monthYear.group(2));
            }
            Matcher yearMonth = RegexConstants.Dates.YEAR_MONTH_LOOSE_PATTERN.matcher(text);
            if (yearMonth.find()) {
                return formatFirstRegistration(Integer.parseInt(yearMonth.group(1)), Integer.parseInt(yearMonth.group(2)));
            }
            return null;
        }

        private String formatEnglishMonthYear(String monthToken, String year) {
            String[] names = new String[] {
                    "jan", "feb", "mar", "apr", "may", "jun",
                    "jul", "aug", "sep", "oct", "nov", "dec"
            };
            String key = monthToken.toLowerCase().replace(".", "");
            if (key.startsWith("sept")) {
                key = "sep";
            }
            for (int i = 0; i < names.length; i++) {
                if (key.startsWith(names[i])) {
                    return formatFirstRegistration(Integer.parseInt(year), i + 1);
                }
            }
            return monthToken + " " + year;
        }

        private String formatFirstRegistration(int year, int month) {
            if (month >= 1 && month <= 12) {
                return monthName(month) + " " + year;
            }
            return String.valueOf(year);
        }

        private int[] extractEraDateNearLabel(String text) {
            Matcher label = RegexConstants.AuctionSheet.Identity.FIRST_REG_LABEL.matcher(text);
            while (label.find()) {
                int[] slash = slashRegistrationNear(text, label.start());
                if (slash != null) {
                    return slash;
                }
                int from = label.start();
                int to = Math.min(text.length(), label.end() + 140);
                String window = text.substring(from, to);
                int[] parsed = extractEraDate(window, false);
                if (parsed != null) {
                    return parsed;
                }
                int[] yen = eraFromYen(window);
                if (yen != null) {
                    return yen;
                }
            }
            Matcher yearMonth = RegexConstants.AuctionSheet.Identity.MODEL_YEAR_LABEL.matcher(text);
            if (yearMonth.find()) {
                int to = Math.min(text.length(), yearMonth.end() + 40);
                return extractEraDate(text.substring(yearMonth.start(), to), false);
            }
            return null;
        }

        private int[] extractEraDateBesideLot(String text) {
            Matcher lot = RegexConstants.AuctionSheet.Identity.LOT_ERA
                    .matcher(text);
            if (lot.find()) {
                return extractEraDate(lot.group(2).replaceFirst(RegexConstants.Text.LEADING_G, "R"), false);
            }
            return null;
        }

        private int[] extractEraDate(String window, boolean headerOnly) {
            Matcher reiwa = RegexConstants.AuctionSheet.Identity.REIWA.matcher(window);
            if (reiwa.find()) {
                int eraYear = "元".equals(reiwa.group(1)) ? 1 : Integer.parseInt(reiwa.group(1));
                int month = Integer.parseInt(reiwa.group(2));
                if (eraYear >= 1 && eraYear <= 15 && month >= 1 && month <= 12) {
                    return new int[] {toWesternYear("令和", reiwa.group(1)), month};
                }
            }
            Matcher heisei = RegexConstants.AuctionSheet.Identity.HEISEI.matcher(window);
            if (heisei.find()) {
                int eraYear = Integer.parseInt(heisei.group(1));
                int month = Integer.parseInt(heisei.group(2));
                if (eraYear >= 1 && eraYear <= 31 && month >= 1 && month <= 12) {
                    return new int[] {toWesternYear("平成", heisei.group(1)), month};
                }
            }
            int[] yen = eraFromYen(window);
            if (yen != null) {
                return yen;
            }
            Matcher jpYearMonth = RegexConstants.Dates.JP_YEAR_MONTH_PATTERN.matcher(window);
            if (jpYearMonth.find()) {
                int eraYear = Integer.parseInt(jpYearMonth.group(1));
                int month = Integer.parseInt(jpYearMonth.group(2));
                if (month >= 1 && month <= 12) {
                    if (eraYear >= 9 && eraYear <= 31) {
                        return new int[] {1988 + eraYear, month};
                    }
                    if (eraYear >= 1 && eraYear <= 8) {
                        return new int[] {2018 + eraYear, month};
                    }
                }
            }
            if (headerOnly) {
                Matcher gAsR = RegexConstants.AuctionSheet.Identity.G_AS_R.matcher(window.toUpperCase());
                if (gAsR.find()) {
                    int month = Integer.parseInt(gAsR.group(2));
                    return new int[] {2018 + Integer.parseInt(gAsR.group(1)), month};
                }
            }
            Matcher two = RegexConstants.AuctionSheet.Identity.FIRST_REG_NUMBERS.matcher(window);
            while (two.find()) {
                String around = window.substring(Math.max(0, two.start(1) - 2), Math.min(window.length(), two.end(2) + 2))
                        .toUpperCase(Locale.ROOT);
                if (around.contains("WD")) {
                    continue;
                }
                int[] parsed = toEraYearMonth(Integer.parseInt(two.group(1)), Integer.parseInt(two.group(2)));
                if (parsed != null) {
                    return parsed;
                }
            }
            return null;
        }

        private int[] slashRegistrationNear(String text, int anchor) {
            Matcher slash = Pattern.compile("(?<!\\d)(\\d{1,2})\\s*[/／]\\s*(\\d{1,2})\\s*月").matcher(text);
            int[] best = null;
            int bestDistance = Integer.MAX_VALUE;
            while (slash.find()) {
                int[] parsed = toEraYearMonth(Integer.parseInt(slash.group(1)), Integer.parseInt(slash.group(2)));
                if (parsed == null) {
                    continue;
                }
                int distance = Math.abs(slash.start() - anchor);
                if (distance <= 240 && distance < bestDistance) {
                    bestDistance = distance;
                    best = parsed;
                }
            }
            return best;
        }

        private int[] toEraYearMonth(int eraYear, int month) {
            if (month < 1 || month > 12) {
                return null;
            }
            if (eraYear >= 9 && eraYear <= 31) {
                return new int[] {1988 + eraYear, month};
            }
            if (eraYear >= 1 && eraYear <= 8) {
                return new int[] {2018 + eraYear, month};
            }
            return null;
        }

        private int[] eraFromYen(String window) {
            Matcher yen = RegexConstants.AuctionSheet.Identity.ERA_AS_YEN.matcher(window);
            if (!yen.find()) {
                return null;
            }
            int eraYear = Integer.parseInt(yen.group(1));
            int month = Integer.parseInt(yen.group(2));
            if (month < 1 || month > 12) {
                return null;
            }
            if (eraYear >= 9 && eraYear <= 31) {
                return new int[] {1988 + eraYear, month};
            }
            if (eraYear >= 1 && eraYear <= 8) {
                return new int[] {2018 + eraYear, month};
            }
            return null;
        }

        private String monthName(int month) {
            String[] names = new String[] {
                    "", "January", "February", "March", "April", "May", "June",
                    "July", "August", "September", "October", "November", "December"
            };
            if (month >= 1 && month <= 12) {
                return names[month];
            }
            return String.valueOf(month);
        }

        private String extract(String text, String[] keys) {
            for (String key : keys) {
                String quoted = Pattern.quote(key);
                if (key.matches(RegexConstants.Text.STARTS_WITH_LETTER)) {
                    quoted = RegexConstants.Labeled.notAdjacentToLetters(quoted);
                }
                Pattern pattern = RegexConstants.AuctionSheet.Identity.valueAfterQuotedKey(quoted);
                Matcher matcher = pattern.matcher(text);
                while (matcher.find()) {
                    String sameLine = cleanValue(matcher.group(1));
                    if (hasContent(sameLine) && !isFieldLabel(sameLine)) {
                        return sameLine;
                    }
                    String next = nextLine(text, matcher.end());
                    if (hasContent(next) && !isFieldLabel(next)) {
                        return cleanValue(next);
                    }
                }
            }
            return null;
        }

        private String nextLine(String text, int from) {
            int nl = text.indexOf('\n', from);
            if (nl < 0) {
                return null;
            }
            int end = text.indexOf('\n', nl + 1);
            if (end < 0) {
                end = text.length();
            }
            return text.substring(nl + 1, end).trim();
        }

        private String extractChassis(String text, String modelCode) {
            String labeled = extract(text, new String[] {"車台番号", "Chassis number", "Chassis no", "Frame number", "VIN"});
            String digits = null;
            if (labeled != null) {
                String cleaned = codeHaystack(labeled).replaceAll(RegexConstants.Text.CHASSIS_CHARS, "");
                Matcher full = RegexConstants.Identifiers.CHASSIS_CAPTURE.matcher(cleaned);
                if (full.find()) {
                    return full.group(1);
                }
                if (cleaned.matches(RegexConstants.Identifiers.CHASSIS_SHAPE)) {
                    return cleaned;
                }
                Matcher labeledDigits = RegexConstants.AuctionSheet.Identity.CHASSIS_DIGITS.matcher(cleaned);
                if (labeledDigits.find()) {
                    digits = labeledDigits.group(1);
                }
            }
            if (digits == null) {
                Matcher suffix = RegexConstants.AuctionSheet.Identity.CHASSIS_LABELED_DIGITS
                        .matcher(text);
                if (suffix.find()) {
                    digits = suffix.group(1);
                }
            }
            if (digits != null) {
                String prefix = chassisPrefix(modelCode);
                return prefix == null ? digits : prefix + "-" + digits;
            }
            Matcher matcher = RegexConstants.Identifiers.CHASSIS_CAPTURE.matcher(codeHaystack(text));
            if (matcher.find()) {
                return matcher.group(1);
            }
            return null;
        }

        private String chassisPrefix(String modelCode) {
            if (modelCode == null || modelCode.trim().isEmpty()) {
                return null;
            }
            int dash = modelCode.lastIndexOf('-');
            if (dash >= 0 && dash < modelCode.length() - 1) {
                return modelCode.substring(dash + 1);
            }
            return modelCode;
        }

        private String extractModelCode(String text) {
            String haystack = codeHaystack(text);
            String labeled = extract(text, new String[] {"型式", "Model code", "Model type"});
            if (labeled != null) {
                Matcher labeledCode = RegexConstants.Identifiers.MODEL_CODE_OPTIONAL_SEP
                        .matcher(codeHaystack(labeled));
                if (labeledCode.find()) {
                    return normalizeKnownModelCode(labeledCode.group(1).replace(' ', '-'));
                }
                String cleaned = codeHaystack(labeled).replaceAll(RegexConstants.Text.CHASSIS_CHARS, "");
                if (cleaned.length() >= 4) {
                    return cleaned;
                }
            }
            Matcher matcher = RegexConstants.Identifiers.MODEL_CODE_CAPTURE.matcher(haystack);
            if (matcher.find()) {
                return normalizeKnownModelCode(matcher.group(1));
            }
            Matcher spaced = RegexConstants.Identifiers.MODEL_CODE_SPACED.matcher(haystack);
            if (spaced.find()) {
                return normalizeKnownModelCode(spaced.group(1).replace(' ', '-'));
            }
            return null;
        }

        private String normalizeKnownModelCode(String code) {
            if (code == null) {
                return null;
            }
            String upper = codeHaystack(code);
            for (Map.Entry<String, String[]> entry : MODEL_SPECS.entrySet()) {
                if (upper.endsWith(entry.getKey()) || upper.contains("-" + entry.getKey())) {
                    return entry.getValue()[0];
                }
            }
            return code;
        }

        private String codeHaystack(String text) {
            return text.toUpperCase()
                    .replace('Ｏ', '0')
                    .replace('O', '0')
                    .replaceAll("NHP[I1]0", "NHP10")
                    .replace("DAA-NHP", "DBA-NHP");
        }

        private String extractMileage(String text) {
            Matcher grid = RegexConstants.AuctionSheet.Specs.MILEAGE_DIGIT_GRID.matcher(text);
            if (grid.find()) {
                return grid.group(1).replaceAll("\\s+", "") + " km";
            }
            Matcher withUnit = RegexConstants.AuctionSheet.Specs.MILEAGE_LABELED_UNIT
                    .matcher(text);
            if (withUnit.find()) {
                return withUnit.group(1).replace(",", "").replace(".", "") + " km";
            }
            Matcher labeled = RegexConstants.AuctionSheet.Specs.MILEAGE_LABELED
                    .matcher(text);
            if (labeled.find()) {
                String digits = labeled.group(1).replace(",", "").replace(".", "");
                if (!digits.isEmpty()) {
                    return digits + " km";
                }
            }
            Matcher dotted = RegexConstants.AuctionSheet.Specs.KM_DOTTED.matcher(text);
            if (dotted.find()) {
                return dotted.group(1).replace(",", "").replace(".", "") + " km";
            }
            Matcher spaced = RegexConstants.AuctionSheet.Specs.KM_SPACED.matcher(text);
            if (spaced.find()) {
                return spaced.group(1) + spaced.group(2) + " km";
            }
            Matcher matcher = RegexConstants.AuctionSheet.Specs.KM_PLAIN.matcher(text);
            if (matcher.find()) {
                String digits = matcher.group(1);
                int from = Math.max(0, matcher.start() - 8);
                String before = text.substring(from, matcher.start()).toLowerCase();
                if (!before.contains("cc")) {
                    return digits + " km";
                }
            }
            return null;
        }

        private String extractEngine(String text) {
            Matcher labeledComma = RegexConstants.AuctionSheet.Specs.CC_LABELED_COMMA
                    .matcher(text);
            if (labeledComma.find()) {
                return labeledComma.group(1) + labeledComma.group(2) + " cc";
            }
            Matcher labeled = RegexConstants.AuctionSheet.Specs.CC_LABELED
                    .matcher(text);
            if (labeled.find()) {
                return labeled.group(1) + " cc";
            }
            Matcher ccComma = RegexConstants.AuctionSheet.Specs.CC_COMMA.matcher(text);
            if (ccComma.find()) {
                return ccComma.group(1) + ccComma.group(2) + " cc";
            }
            Matcher cc = RegexConstants.AuctionSheet.Specs.CC.matcher(text);
            if (cc.find()) {
                return cc.group(1) + " cc";
            }
            return null;
        }

        private int toWesternYear(String era, String number) {
            int n = "元".equals(number) ? 1 : Integer.parseInt(number);
            if ("令和".equals(era)) {
                return 2018 + n;
            }
            if ("平成".equals(era)) {
                return 1988 + n;
            }
            return 1925 + n;
        }

        private String extractLot(String text, String mileage) {
            String mileageDigits = mileage == null ? "" : mileage.replaceAll(RegexConstants.Text.DIGITS_ONLY, "");
            Matcher labeled = RegexConstants.AuctionSheet.Identity.LOT_LABELED
                    .matcher(text);
            if (labeled.find()) {
                String raw = labeled.group(1);
                if (raw.length() >= 2 && !raw.equals(mileageDigits) && !isUnlikelyLot(raw, mileageDigits, text)) {
                    return raw;
                }
            }
            String extracted = extract(text, new String[] {
                    "出品番号", "出品No", "出品NO", "ロット", "Lot number", "Lot no", "Exhibition number", "Listing number"
            });
            if (extracted != null) {
                Matcher digits = RegexConstants.AuctionSheet.Identity.LOT_DIGITS.matcher(extracted);
                if (digits.find()) {
                    String lot = normalizeLot(digits.group(1), mileageDigits);
                    if (lot != null && !isUnlikelyLot(lot, mileageDigits, text)) {
                        return lot;
                    }
                }
            }
            String head = text.substring(0, Math.min(text.length(), 900));
            Matcher rows = RegexConstants.AuctionSheet.Identity.LOT_LINE.matcher(head);
            String best = null;
            int bestCount = 0;
            while (rows.find()) {
                String candidate = normalizeLot(rows.group(1), mileageDigits);
                if (candidate == null || isUnlikelyLot(candidate, mileageDigits, text)) {
                    continue;
                }
                int count = countToken(head, candidate);
                if (count > bestCount) {
                    best = candidate;
                    bestCount = count;
                }
            }
            if (best != null) {
                return best;
            }
            Matcher any = RegexConstants.AuctionSheet.Identity.LOT_LOOSE.matcher(head);
            while (any.find()) {
                String candidate = normalizeLot(any.group(1), mileageDigits);
                if (candidate != null && !isUnlikelyLot(candidate, mileageDigits, text)) {
                    return candidate;
                }
            }
            return null;
        }

        private String normalizeLot(String digits, String mileageDigits) {
            if (digits == null || digits.length() < 3) {
                return null;
            }
            if (digits.equals(mileageDigits)) {
                return null;
            }
            return digits;
        }

        private boolean isUnlikelyLot(String digits, String mileageDigits, String text) {
            if (digits.equals(mileageDigits)) {
                return true;
            }
            if (digits.matches(RegexConstants.AuctionSheet.Specs.ENGINE_SIZES)) {
                return true;
            }
            if (text.contains(digits + " km") || text.contains(digits + "km")) {
                return true;
            }
            return RegexConstants.Identifiers.chassisContainingDigits(digits).matcher(text.toUpperCase()).find();
        }

        private int countToken(String text, String token) {
            Matcher matcher = RegexConstants.Identifiers.tokenNotTouchingDigits(token).matcher(text);
            int count = 0;
            while (matcher.find()) {
                count++;
            }
            return count;
        }

        private String extractAuctionGrade(String text) {
            Matcher matcher = RegexConstants.AuctionSheet.Grade.EVALUATION
                    .matcher(text);
            if (matcher.find()) {
                return matcher.group(1);
            }
            String labeled = extract(text, new String[] {
                    "評価点", "評点", "点数", "総合評価", "評価", "Evaluation", "Rating", "Auction grade", "Overall grade"
            });
            if (labeled != null && !labeled.toLowerCase().startsWith("score")) {
                Matcher value = RegexConstants.AuctionSheet.Grade.EVAL_VALUE.matcher(labeled.trim());
                if (value.find() && labeled.trim().length() <= 3) {
                    return value.group(1);
                }
            }
            Matcher besideGrade = RegexConstants.AuctionSheet.Grade.G_GRADE.matcher(text);
            if (besideGrade.find()) {
                return besideGrade.group(1);
            }
            return null;
        }

        private String extractPanelGrade(String text, String... labels) {
            StringBuilder alt = new StringBuilder();
            for (String item : labels) {
                if (alt.length() > 0) {
                    alt.append('|');
                }
                alt.append(Pattern.quote(item));
            }
            String label = RegexConstants.Labeled.nonCapturingGroup(alt.toString())
                    + RegexConstants.AuctionSheet.Grade.NOT_COLOR;
            Matcher matcher = RegexConstants.AuctionSheet.Grade.gradeLetterAfterLabel(label)
                    .matcher(text);
            while (matcher.find()) {
                if (isGradeLetterContext(text, matcher.start(1))) {
                    return matcher.group(1).toUpperCase();
                }
            }
            Matcher nextLine = RegexConstants.AuctionSheet.Grade.gradeLetterOnNextLineAfterLabel(label).matcher(text);
            while (nextLine.find()) {
                if (isGradeLetterContext(text, nextLine.start(1))) {
                    return nextLine.group(1).toUpperCase();
                }
            }
            return null;
        }

        private String extractGrade(String text) {
            String raw = acceptVehicleGrade(extract(text, new String[] {"グレード", "Vehicle grade", "Trim"}));
            if (raw != null) {
                return raw;
            }
            Matcher labeled = RegexConstants.AuctionSheet.Identity.GRADE_NAME
                    .matcher(text);
            if (labeled.find()) {
                return acceptVehicleGrade(cleanValue(labeled.group(1)));
            }
            return null;
        }

        private String acceptVehicleGrade(String raw) {
            if (!hasContent(raw) || isFieldLabel(raw)) {
                return null;
            }
            String trimmed = raw.replaceAll(RegexConstants.Text.WHITESPACE, " ").trim();
            if (isSpecToken(trimmed) || trimmed.matches(".*\\d{3,}.*") || trimmed.toLowerCase().contains("yen")) {
                return null;
            }
            if (isVehicleGrade(trimmed) || trimmed.matches("(?i)[A-Z][A-Z0-9.+]{0,3}")) {
                return trimmed;
            }
            return null;
        }

        private boolean isVehicleGrade(String value) {
            if (!hasContent(value)) {
                return false;
            }
            return !value.trim().matches(RegexConstants.AuctionSheet.Grade.GRADE_TOKEN);
        }

        private String extractBodyStyle(String text) {
            String labeled = extract(text, new String[] {"ドア形状", "ドア・形状", "Door shape", "Doors"});
            if (labeled != null && labeled.toUpperCase().contains("WD") && !labeled.contains("ドア")
                    && !labeled.toUpperCase().contains("SD") && !labeled.toUpperCase().contains("HB")) {
                labeled = null;
            }
            String fromLabel = bodyStyleFromToken(labeled);
            if (fromLabel != null) {
                return fromLabel;
            }
            return bodyStyleFromToken(text);
        }

        private String bodyStyleFromToken(String text) {
            if (text == null) {
                return null;
            }
            String upper = text.toUpperCase();
            if (text.length() <= 40 && upper.contains("WD") && !text.contains("ドア")
                    && !upper.contains("SD") && !upper.contains("HB") && !text.contains("ハコ")) {
                return null;
            }
            Matcher any = RegexConstants.AuctionSheet.Specs.DOORS_ANY
                    .matcher(text);
            if (any.find()) {
                String n = any.group(1) != null ? any.group(1)
                    : (any.group(2) != null ? any.group(2)
                    : (any.group(3) != null ? any.group(3) : any.group(4)));
                return n + "-door";
            }
            Matcher doorsAfterLabel = RegexConstants.AuctionSheet.Specs.DOORS_LABELED
                    .matcher(text);
            if (doorsAfterLabel.find()) {
                return doorsAfterLabel.group(1) + "-door";
            }
            String digits = text.replaceAll(RegexConstants.Text.DIGITS_ONLY, "");
            if (digits.length() == 1 && digits.charAt(0) >= '2' && digits.charAt(0) <= '5') {
                return digits + "-door";
            }
            return null;
        }

        private String extractSeats(String text) {
            Matcher matcher = RegexConstants.AuctionSheet.Specs.SEATS_LABELED.matcher(text);
            if (matcher.find()) {
                return matcher.group(1);
            }
            Matcher people = RegexConstants.AuctionSheet.Specs.SEATS_PEOPLE.matcher(text);
            if (people.find()) {
                return people.group(1);
            }
            return digitsOnly(extract(text, new String[] {"乗車定員", "定員", "Seating capacity", "Passengers"}));
        }

        private String extractFuel(String text) {
            if (text.contains("ハイブリッド") || text.contains("ハイプリッド")
                    || text.toUpperCase().contains("HYBRID")) {
                return "Hybrid";
            }
            String labeled = translateFuel(extract(text, new String[] {"燃料", "Fuel"}));
            if (labeled != null && (labeled.contains("Gasoline") || labeled.contains("Petrol") || labeled.contains("Diesel")
                    || labeled.contains("Hybrid") || labeled.contains("Electric"))) {
                if (labeled.contains("Gasoline") || labeled.contains("Petrol")) {
                    return "Gasoline";
                }
                if (labeled.contains("Diesel")) {
                    return "Diesel";
                }
                if (labeled.contains("Electric")) {
                    return "Electric";
                }
                return "Hybrid";
            }
            if (text.contains("ガソリン") || text.contains("ガソ") || text.contains("がソ") || text.contains("ヵソ")
                    || text.contains("カソ") || text.toUpperCase().contains("GASOLINE")
                    || text.toUpperCase().contains("PETROL")) {
                return "Gasoline";
            }
            if (text.contains("軽油") || text.contains("ディーゼル") || text.toUpperCase().contains("DIESEL")) {
                return "Diesel";
            }
            if (text.contains("電気")) {
                return "Electric";
            }
            return labeled;
        }

        private String extractTransmission(String text) {
            String fromLabel = translateTransmission(extract(text, new String[] {
                    "シフト", "ミッション", "Shift", "Transmission", "Gear"
            }));
            if (fromLabel != null && fromLabel.matches(RegexConstants.AuctionSheet.Grade.TRANSMISSION)) {
                return fromLabel;
            }
            String upper = text.toUpperCase();
            if (upper.contains("CVT") || text.contains("無段")) {
                return "CVT";
            }
            if (upper.contains("IAT")) {
                return "IAT";
            }
            if (upper.contains("F.AT") || upper.contains("FAT")) {
                return "F.AT";
            }
            if (RegexConstants.AuctionSheet.Grade.AT.matcher(upper).find() || text.contains("オート") || text.contains("自動")) {
                return "AT";
            }
            if (upper.contains("MT") || text.contains("マニュアル") || text.contains("手動")) {
                return "MT";
            }
            return fromLabel;
        }

        private String extractAc(String text) {
            Matcher labeled = RegexConstants.AuctionSheet.Grade.AC_LABELED
                    .matcher(text.toUpperCase());
            if (labeled.find()) {
                return labeled.group(1);
            }
            String upper = text.toUpperCase();
            if (upper.contains("AAC")) {
                return "AAC";
            }
            Matcher ac = RegexConstants.AuctionSheet.Grade.AC.matcher(upper);
            if (ac.find()) {
                return "AC";
            }
            return null;
        }

        private String extractHistory(String text) {
            String labeled = extract(text, new String[] {"車歴", "History", "Vehicle history"});
            String source = labeled != null ? labeled : text;
            if (source.contains("レンタ") || (labeled != null && labeled.matches(RegexConstants.AuctionSheet.Grade.RENTAL))) {
                return "Rental";
            }
            if (source.contains("自家用") || (labeled != null && (labeled.contains("自家") || labeled.matches(RegexConstants.AuctionSheet.Grade.PRIVATE)))) {
                return "Private";
            }
            if (source.contains("事業") || (labeled != null && labeled.matches(RegexConstants.AuctionSheet.Grade.COMMERCIAL))) {
                return "Commercial";
            }
            if (labeled != null && labeled.matches(RegexConstants.AuctionSheet.Grade.HISTORY)) {
                return labeled;
            }
            return null;
        }

        private void extractDimensions(AuctionParseResult result, String text) {
            Matcher times = RegexConstants.AuctionSheet.Specs.DIMENSIONS.matcher(text);
            if (times.find()) {
                putDimension(result, times.group(1), times.group(2), times.group(3));
                return;
            }
            Matcher labeled = RegexConstants.AuctionSheet.Specs.DIMENSIONS_LABELED
                    .matcher(text);
            if (labeled.find()) {
                putDimension(result, labeled.group(1), labeled.group(2), labeled.group(3));
                return;
            }
            Matcher length = RegexConstants.AuctionSheet.Specs.LENGTH.matcher(text);
            Matcher width = RegexConstants.AuctionSheet.Specs.WIDTH.matcher(text);
            Matcher height = RegexConstants.AuctionSheet.Specs.HEIGHT.matcher(text);
            if (length.find() && width.find() && height.find()) {
                putDimension(result, length.group(1), width.group(1), height.group(1));
                return;
            }
            Matcher loose = RegexConstants.AuctionSheet.Specs.DIMENSIONS_LOOSE.matcher(text);
            while (loose.find()) {
                if (putDimension(result, loose.group(1), loose.group(2), loose.group(3))) {
                    return;
                }
            }
        }

        private boolean putDimension(AuctionParseResult result, String length, String width, String height) {
            int l = Integer.parseInt(length);
            int w = Integer.parseInt(width);
            int h = Integer.parseInt(height);
            if (l >= 250 && l <= 600 && w >= 120 && w <= 220 && h >= 120 && h <= 220) {
                result.put("lengthCm", l + " cm");
                result.put("widthCm", w + " cm");
                result.put("heightCm", h + " cm");
                return true;
            }
            return false;
        }

        private String extractColor(String text) {
            Matcher labeled = RegexConstants.AuctionSheet.Color.NAME_LABEL
                    .matcher(text);
            while (labeled.find()) {
                String candidate = usableColorName(sameLineAfter(text, labeled.end()));
                if (candidate == null) {
                    String next = nextLine(text, labeled.end());
                    if (!looksLikeChassis(next) && !looksLikeModelCode(next)) {
                        candidate = usableColorName(next);
                    }
                }
                if (candidate != null) {
                    return candidate;
                }
            }
            return null;
        }

        private String usableColorName(String value) {
            if (!hasContent(value) || isFieldLabel(value) || isSpecToken(value) || isPanelGradeToken(value)) {
                return null;
            }
            if (isPaintColorCode(value)) {
                return null;
            }
            String translated = translateColor(value);
            if (!hasContent(translated) || isPaintColorCode(translated) || isPanelGradeToken(translated)) {
                return null;
            }
            String cleaned = getString(translated);
            if (!hasContent(cleaned) || isPaintColorCode(cleaned) || isPanelGradeToken(cleaned)
                    || looksLikeChassis(cleaned) || looksLikeModelCode(cleaned)) {
                return null;
            }
            return cleaned;
        }

        private static String getString(String translated) {
            String cleaned = translated.replaceAll(RegexConstants.Text.WHITESPACE, " ").trim();
            cleaned = cleaned.replaceAll(RegexConstants.AuctionSheet.Color.STRIP_ROLE, "");
            cleaned = cleaned.replaceAll(RegexConstants.AuctionSheet.Color.STRIP_WORD, "").trim();
            cleaned = cleaned.replaceAll(RegexConstants.AuctionSheet.Color.STRIP_CODE, "").trim();
            cleaned = cleaned.replaceAll(RegexConstants.AuctionSheet.Color.STRIP_CHASSIS, "").trim();
            cleaned = cleaned.replaceAll(RegexConstants.AuctionSheet.Color.STRIP_MODEL, "").trim();
            cleaned = cleaned.replaceAll(RegexConstants.Text.WHITESPACE, " ").trim();
            return cleaned;
        }

        private String extractColorCode(String text) {
            Matcher labeled = RegexConstants.AuctionSheet.Color.CODE_LABEL
                    .matcher(text);
            while (labeled.find()) {
                String code = firstPaintColorCode(sameLineAfter(text, labeled.end()), text);
                if (code != null) {
                    return code;
                }
                String next = nextLine(text, labeled.end());
                if (looksLikeChassis(next) || looksLikeModelCode(next)) {
                    continue;
                }
                code = firstPaintColorCode(next, text);
                if (code != null) {
                    return code;
                }
            }
            return firstPaintColorCode(looseWhiteColorWindow(text), text);
        }

        private String sameLineAfter(String text, int from) {
            if (from >= text.length()) {
                return "";
            }
            int end = text.indexOf('\n', from);
            if (end < 0) {
                end = text.length();
            }
            return cleanValue(text.substring(from, end));
        }

        private String looseWhiteColorWindow(String text) {
            Matcher loose = RegexConstants.Identifiers.WHITE_CODE.matcher(text.toUpperCase());
            if (loose.find() && !text.toUpperCase().contains(loose.group(1) + "-")) {
                return loose.group(1);
            }
            return null;
        }

        private String firstPaintColorCode(String value, String wholeText) {
            if (value == null) {
                return null;
            }
            Matcher matcher = RegexConstants.Identifiers.COLOR_CODE_CAPTURE
                    .matcher(value.toUpperCase());
            String upper = wholeText == null ? value.toUpperCase() : wholeText.toUpperCase();
            while (matcher.find()) {
                String code = matcher.group(1);
                if (isIgnoredColorCode(code) || upper.contains(code + "-") || isPanelGradeToken(code)) {
                    continue;
                }
                return code;
            }
            return null;
        }

        private boolean isPaintColorCode(String value) {
            return value != null && value.trim().toUpperCase().matches(RegexConstants.Identifiers.COLOR_CODE);
        }

        private boolean isPanelGradeToken(String value) {
            return value != null && value.trim().matches(RegexConstants.AuctionSheet.Grade.PANEL_TOKEN_MATCH);
        }

        private boolean looksLikeChassis(String value) {
            return value != null && RegexConstants.Identifiers.CHASSIS_TOKEN
                    .matcher(value).find();
        }

        private boolean looksLikeModelCode(String value) {
            return value != null && RegexConstants.Identifiers.MODEL_CODE.matcher(value).find();
        }

        private String colorFromCode(String code) {
            if (code == null) {
                return null;
            }
            String key = code.toUpperCase();
            if (key.matches(RegexConstants.AuctionSheet.Color.WHITE)) {
                return "White";
            }
            if (key.matches(RegexConstants.AuctionSheet.Color.BLACK)) {
                return "Black";
            }
            if (key.matches(RegexConstants.AuctionSheet.Color.SILVER)) {
                return "Silver";
            }
            return null;
        }

        private boolean isIgnoredColorCode(String code) {
            return code.matches(RegexConstants.AuctionSheet.Color.IGNORED);
        }

        private void fillPanelGradesFromNoise(AuctionParseResult result, String text) {
            if (result.getFields().get("exteriorGrade") != null && result.getFields().get("interiorGrade") != null) {
                return;
            }
            Matcher pair = RegexConstants.AuctionSheet.Grade.PAIR.matcher(text);
            if (pair.find()) {
                if (result.getFields().get("exteriorGrade") == null) {
                    result.put("exteriorGrade", pair.group(1).toUpperCase());
                }
                if (result.getFields().get("interiorGrade") == null) {
                    result.put("interiorGrade", pair.group(2).toUpperCase());
                }
            }
        }

        private String cleanValue(String value) {
            if (value == null) {
                return null;
            }
            String cleaned = value.replaceAll(RegexConstants.Text.PIPE, " ").trim();
            String[] stop = new String[] {"車台番号", "車名", "型式", "年式", "走行", "カラー", "外装色", "内装色",
                    "排気量", "シフト", "燃料", "評価点", "出品番号", "ドア形状", "乗車定員", "グレード", "車検",
                    "車歴", "エアコン", "諸元", "セールスポイント", "純正装備", "リサイクル",
                    "Chassis number", "Vehicle name", "Car name", "Model code", "First registration",
                    "Mileage", "Exterior color", "Interior color", "Displacement", "Engine size",
                    "Transmission", "Fuel", "Evaluation", "Lot number", "Door shape",
                    "Seating capacity", "Grade", "History", "Air conditioner", "Specifications"};
            String lower = cleaned.toLowerCase();
            for (String s : stop) {
                int idx = lower.indexOf(s.toLowerCase());
                if (idx > 0) {
                    cleaned = cleaned.substring(0, idx);
                    lower = cleaned.toLowerCase();
                }
            }
            return cleaned.trim();
        }

        private boolean isFieldLabel(String value) {
            if (value == null) {
                return false;
            }
            String trimmed = value.trim();
            String[] labels = new String[] {"車台番号", "車名", "型式", "年式", "走行", "カラー", "外装色", "内装色",
                    "排気量", "シフト", "燃料", "評価点", "出品番号", "ドア形状", "乗車定員", "グレード", "車検",
                    "車歴", "エアコン", "諸元", "セールスポイント", "純正装備", "リサイクル", "登録番号",
                    "最大積載", "輸入車", "保証書", "検査員", "注意事項",
                    "Chassis number", "Vehicle name", "Car name", "Model name", "Model code",
                    "First registration", "Mileage", "Exterior color", "Interior color",
                    "Displacement", "Engine size", "Transmission", "Fuel", "Evaluation",
                    "Lot number", "Door shape", "Door/shape", "Seating capacity", "Grade", "History",
                    "Air conditioner", "Specifications", "Listing number", "Evaluation score",
                    "Manufacturer", "Selling points", "Vehicle history"};
            String lower = trimmed.toLowerCase();
            for (String label : labels) {
                String key = label.toLowerCase();
                if (lower.equals(key) || lower.startsWith(key)) {
                    return true;
                }
            }
            return false;
        }

        private boolean isSpecToken(String value) {
            if (value == null) {
                return false;
            }
            String token = value.trim().toUpperCase().split(RegexConstants.Text.WHITESPACE)[0].replace(".", "");
            return token.matches(RegexConstants.AuctionSheet.Grade.SPEC_TOKEN);
        }

        private boolean hasContent(String value) {
            return value != null && !value.replaceAll(RegexConstants.Text.LABEL_PUNCT, "").isEmpty();
        }

        private String digitsOnly(String value) {
            if (value == null) {
                return null;
            }
            String digits = value.replaceAll(RegexConstants.Text.DIGITS_ONLY, "");
            return digits.isEmpty() ? null : digits;
        }

        private String translateMaker(String value) {
            return translator.translateJaToEn(value);
        }

        private String translateColor(String value) {
            String mapped = japaneseColor(value);
            if (mapped != null) {
                return mapped;
            }
            return translator.translateJaToEn(value);
        }

        private String japaneseColor(String value) {
            if (value == null || value.isEmpty()) {
                return null;
            }
            if (value.contains("ブルー") || value.contains("青") || value.contains("紺")) {
                return "Blue";
            }
            if (value.contains("ホワイト") || value.contains("白") || value.contains("パール")) {
                return "White";
            }
            if (value.contains("ブラック") || value.contains("黒")) {
                return "Black";
            }
            if (value.contains("シルバー") || value.contains("銀")) {
                return "Silver";
            }
            if (value.contains("グレー") || value.contains("グレイ") || value.contains("灰")) {
                return "Gray";
            }
            if (value.contains("レッド") || value.contains("赤")) {
                return "Red";
            }
            if (value.contains("グリーン") || value.contains("緑")) {
                return "Green";
            }
            if (value.contains("ベージュ")) {
                return "Beige";
            }
            if (value.contains("ゴールド") || value.contains("金")) {
                return "Gold";
            }
            if (value.contains("イエロー") || value.contains("黄")) {
                return "Yellow";
            }
            if (value.contains("ブラウン") || value.contains("茶")) {
                return "Brown";
            }
            if (value.contains("ピンク")) {
                return "Pink";
            }
            if (value.contains("パープル") || value.contains("紫")) {
                return "Purple";
            }
            return null;
        }

        private String translateTransmission(String value) {
            String source = value == null ? "" : value.toUpperCase();
            if (source.contains("CVT") || (value != null && value.contains("無段"))) {
                return "CVT";
            }
            if (source.contains("IAT")) {
                return "IAT";
            }
            if (source.contains("F.AT") || source.contains("FAT")) {
                return "F.AT";
            }
            if (source.contains("AT") || (value != null && (value.contains("オート") || value.contains("自動")))) {
                return "AT";
            }
            if (source.contains("MT") || (value != null && (value.contains("マニュアル") || value.contains("手動")))) {
                return "MT";
            }
            return value;
        }

        private String translateFuel(String value) {
            String english = englishValue(value);
            String fuel = canonicalFuel(english == null ? value : english);
            return fuel == null ? english : fuel;
        }

        private String nullToEmpty(String value) {
            return value == null ? "" : value;
        }

        private String firstNonNull(String first, String second) {
            if (first != null && !first.trim().isEmpty()) {
                return first;
            }
            return second;
        }
    }

    /**
     * Request options for the auction-sheet custom extractor.
     * That processor rejects a call unless the request names at least one entity type.
     */
    public static final class AuctionSheetDocumentAi {

        private AuctionSheetDocumentAi() {
        }

        public static Map<String, Object> processOptions() {
            return DocumentAiConstants.customExtractorOptions(DocumentAiConstants.AUCTION_FIELDS);
        }
    }
}
