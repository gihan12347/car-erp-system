package com.carsale.erp.shared.document.document;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.carsale.erp.shared.document.DocumentParser;
import com.carsale.erp.shared.dto.SaleProgress;
import com.carsale.erp.shared.ocr.DocumentAiClient;
import com.carsale.erp.shared.regex.RegexConstants;
import com.carsale.erp.shared.utils.Utils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.carsale.erp.importpipeline.util.AuctionParseResult;

@Service
public class ExportCertificateParser implements DocumentParser {

    private static final Map<String, String> TYPE_TO_FIELD = new LinkedHashMap<>();
    private static final Set<String> DATE_FIELDS = new HashSet<>();

    private static final Pattern DAY_NAMED_MONTH_YEAR_PATTERN = Pattern.compile(
            "^(\\d{1,2})(?:st|nd|rd|th)?[,\\s./-]+(" + RegexConstants.Dates.MONTH_NAME + ")\\.?[,\\s./-]+(\\d{4})\\.?$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern NAMED_MONTH_DAY_YEAR_PATTERN = Pattern.compile(
            "^(" + RegexConstants.Dates.MONTH_NAME + ")\\.?[,\\s./-]+(\\d{1,2})(?:st|nd|rd|th)?[,\\s./-]+(\\d{4})\\.?$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern YEAR_NAMED_MONTH_DAY_PATTERN = Pattern.compile(
            "^(\\d{4})[,\\s./-]+(" + RegexConstants.Dates.MONTH_NAME + ")\\.?[,\\s./-]+(\\d{1,2})(?:st|nd|rd|th)?\\.?$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern NAMED_MONTH_YEAR_FLEX_PATTERN = Pattern.compile(
            "^(" + RegexConstants.Dates.MONTH_NAME + ")\\.?[,\\s./-]+(\\d{4})\\.?$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern YEAR_NAMED_MONTH_FLEX_PATTERN = Pattern.compile(
            "^(\\d{4})[,\\s./-]+(" + RegexConstants.Dates.MONTH_NAME + ")\\.?$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern FIND_DAY_NAMED_MONTH_YEAR_PATTERN = Pattern.compile(
            "\\b(\\d{1,2})(?:st|nd|rd|th)?[,\\s./-]+(" + RegexConstants.Dates.MONTH_NAME + ")\\.?[,\\s./-]+(\\d{4})\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern FIND_NAMED_MONTH_DAY_YEAR_PATTERN = Pattern.compile(
            "\\b(" + RegexConstants.Dates.MONTH_NAME + ")\\.?[,\\s./-]+(\\d{1,2})(?:st|nd|rd|th)?[,\\s./-]+(\\d{4})\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern FIND_DAY_MONTH_YEAR_NUMERIC_PATTERN = Pattern.compile(
            "\\b(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})\\b"
    );
    private static final Pattern FIND_YEAR_MONTH_DAY_NUMERIC_PATTERN = Pattern.compile(
            "\\b(\\d{4})[/.-](\\d{1,2})[/.-](\\d{1,2})\\b"
    );

    static {
        TYPE_TO_FIELD.put("address_of_owner", "ownerAddress");
        TYPE_TO_FIELD.put("address_of_user", "userAddress");
        TYPE_TO_FIELD.put("chassis_no", "chassisVin");
        TYPE_TO_FIELD.put("classified_no", "classificationNo");
        TYPE_TO_FIELD.put("date", "issueDate");
        TYPE_TO_FIELD.put("director_general_land_transport_branch", "directorGeneralLandTransportBranch");
        TYPE_TO_FIELD.put("displacement", "engineCapacity");
        TYPE_TO_FIELD.put("export_scheduled_day", "exportScheduledDate");
        TYPE_TO_FIELD.put("first_registration_date", "firstRegDate");
        TYPE_TO_FIELD.put("form_of_vehicle", "bodyType");
        TYPE_TO_FIELD.put("gross_weight_of_vehicle", "grossWeightKg");
        TYPE_TO_FIELD.put("height", "heightCm");
        TYPE_TO_FIELD.put("length", "lengthCm");
        TYPE_TO_FIELD.put("max_carrying_capacity", "maxCarry");
        TYPE_TO_FIELD.put("motor_vehicle_registration_no", "registrationNo");
        TYPE_TO_FIELD.put("name_of_owner", "ownerName");
        TYPE_TO_FIELD.put("name_of_user", "userName");
        TYPE_TO_FIELD.put("parking_place", "localityOfUse");
        TYPE_TO_FIELD.put("private_or_commercial", "purpose");
        TYPE_TO_FIELD.put("registration_date", "registrationDate");
        TYPE_TO_FIELD.put("seating_capacity", "seatingCapacity");
        TYPE_TO_FIELD.put("specification_no", "specificationNo");
        TYPE_TO_FIELD.put("type_of_fuel", "fuelType");
        TYPE_TO_FIELD.put("type_of_vehicle", "vehicleClassification");
        TYPE_TO_FIELD.put("usage", "useType");
        TYPE_TO_FIELD.put("weight_of_front_front_axel", "frontAxleWeight");
        TYPE_TO_FIELD.put("weight_of_front_rear_axel", "frWeight");
        TYPE_TO_FIELD.put("weight_of_rear_front_axel", "rfWeight");
        TYPE_TO_FIELD.put("weight_of_rear_rear_axel", "rearAxleWeight");
        TYPE_TO_FIELD.put("weight_of_vehicle", "weightKg");
        TYPE_TO_FIELD.put("width", "widthCm");

        DATE_FIELDS.add("issueDate");
        DATE_FIELDS.add("exportScheduledDate");
        DATE_FIELDS.add("registrationDate");
        DATE_FIELDS.add("firstRegDate");
    }

    private final String processorId;

    public ExportCertificateParser(
            @Value("${app.ocr.documentAi.exportCertificateProcessorId:}") String processorId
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
                String field = Utils.mapDocumentTypeToField(entity.getType(), TYPE_TO_FIELD);
                if (field == null || result.getFields().containsKey(field)) {
                    continue;
                }
                String value = cleanDocumentAiValue(field, entity.getValue());
                if (isFullDateField(field) && value != null && extractFullIsoDate(entity.getValue()) == null) {
                    String yearMonth = toIsoMonth(entity.getValue());
                    String resolved = findUniqueFullDateInText(documentAi.getText(), yearMonth);
                    if (resolved != null) {
                        value = resolved.replace('-', '/');
                    }
                }
                result.put(field, value);
            }
        }
        Utils.finish(result, "Document AI (export certificate)");
        return result;
    }

    @Override
    public String getProcessorId() {
        return this.processorId;
    }

    @Override
    public String getDocumentName() {
        return "export certificate";
    }

    @Override
    public String getOcrLanguage() {
        return "eng";
    }

    static String cleanDocumentAiValue(String field, String raw) {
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
        if (DATE_FIELDS.contains(field)) {
            return toSlashDate(value);
        }
        return value;
    }

    private static boolean isFullDateField(String field) {
        return "exportScheduledDate".equals(field)
                || "registrationDate".equals(field)
                || "issueDate".equals(field);
    }

    public static String extractFullIsoDate(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().replaceAll("\\s+", " ");
        if (value.isEmpty()) {
            return null;
        }
        Matcher isoDateTime = RegexConstants.Dates.ISO_DATE_TIME_PATTERN.matcher(value);
        if (isoDateTime.matches()) {
            return isoDateTime.group(1);
        }
        Matcher iso = RegexConstants.Dates.ISO_DATE_PATTERN.matcher(value);
        if (iso.find()) {
            return iso.group();
        }
        Matcher yearMonthDay = RegexConstants.Dates.YEAR_MONTH_DAY_NUMERIC_PATTERN.matcher(value);
        if (yearMonthDay.matches()) {
            return Utils.formatDate(
                    Integer.parseInt(yearMonthDay.group(1)),
                    Integer.parseInt(yearMonthDay.group(2)),
                    Integer.parseInt(yearMonthDay.group(3))
            );
        }
        Matcher dayMonthYear = RegexConstants.Dates.DAY_MONTH_YEAR_NUMERIC_PATTERN.matcher(value);
        if (dayMonthYear.matches()) {
            return Utils.formatDate(
                    Integer.parseInt(dayMonthYear.group(3)),
                    Integer.parseInt(dayMonthYear.group(2)),
                    Integer.parseInt(dayMonthYear.group(1))
            );
        }
        Matcher dayNamedMonthYear = DAY_NAMED_MONTH_YEAR_PATTERN.matcher(value);
        if (dayNamedMonthYear.matches()) {
            Integer month = monthNumber(dayNamedMonthYear.group(2));
            if (month != null) {
                return Utils.formatDate(
                        Integer.parseInt(dayNamedMonthYear.group(3)),
                        month,
                        Integer.parseInt(dayNamedMonthYear.group(1))
                );
            }
        }
        Matcher namedMonthDayYear = NAMED_MONTH_DAY_YEAR_PATTERN.matcher(value);
        if (namedMonthDayYear.matches()) {
            Integer month = monthNumber(namedMonthDayYear.group(1));
            if (month != null) {
                return Utils.formatDate(
                        Integer.parseInt(namedMonthDayYear.group(3)),
                        month,
                        Integer.parseInt(namedMonthDayYear.group(2))
                );
            }
        }
        Matcher yearNamedMonthDay = YEAR_NAMED_MONTH_DAY_PATTERN.matcher(value);
        if (yearNamedMonthDay.matches()) {
            Integer month = monthNumber(yearNamedMonthDay.group(2));
            if (month != null) {
                return Utils.formatDate(
                        Integer.parseInt(yearNamedMonthDay.group(1)),
                        month,
                        Integer.parseInt(yearNamedMonthDay.group(3))
                );
            }
        }
        Matcher westernJp = RegexConstants.Dates.WESTERN_JP_YMD_PATTERN.matcher(value);
        if (westernJp.find() && westernJp.group(3) != null) {
            return Utils.formatDate(
                    Integer.parseInt(westernJp.group(1)),
                    Integer.parseInt(westernJp.group(2)),
                    Integer.parseInt(westernJp.group(3))
            );
        }
        Matcher reiwaJp = RegexConstants.Dates.REIWA_YMD_PATTERN.matcher(value);
        if (reiwaJp.find() && reiwaJp.group(3) != null) {
            return Utils.formatDate(
                    2018 + Integer.parseInt(reiwaJp.group(1)),
                    Integer.parseInt(reiwaJp.group(2)),
                    Integer.parseInt(reiwaJp.group(3))
            );
        }
        return null;
    }

    static String findUniqueFullDateInText(String rawText, String targetYearMonth) {
        if (rawText == null || targetYearMonth == null || !targetYearMonth.matches("\\d{4}-\\d{2}")) {
            return null;
        }
        Set<String> matches = new HashSet<>();
        Matcher dayNamed = FIND_DAY_NAMED_MONTH_YEAR_PATTERN.matcher(rawText);
        while (dayNamed.find()) {
            Integer month = monthNumber(dayNamed.group(2));
            if (month != null) {
                addIfMatchesYearMonth(matches, targetYearMonth,
                        Integer.parseInt(dayNamed.group(3)), month, Integer.parseInt(dayNamed.group(1)));
            }
        }
        Matcher namedDay = FIND_NAMED_MONTH_DAY_YEAR_PATTERN.matcher(rawText);
        while (namedDay.find()) {
            Integer month = monthNumber(namedDay.group(1));
            if (month != null) {
                addIfMatchesYearMonth(matches, targetYearMonth,
                        Integer.parseInt(namedDay.group(3)), month, Integer.parseInt(namedDay.group(2)));
            }
        }
        Matcher dmy = FIND_DAY_MONTH_YEAR_NUMERIC_PATTERN.matcher(rawText);
        while (dmy.find()) {
            addIfMatchesYearMonth(matches, targetYearMonth,
                    Integer.parseInt(dmy.group(3)), Integer.parseInt(dmy.group(2)), Integer.parseInt(dmy.group(1)));
        }
        Matcher ymd = FIND_YEAR_MONTH_DAY_NUMERIC_PATTERN.matcher(rawText);
        while (ymd.find()) {
            addIfMatchesYearMonth(matches, targetYearMonth,
                    Integer.parseInt(ymd.group(1)), Integer.parseInt(ymd.group(2)), Integer.parseInt(ymd.group(3)));
        }
        return matches.size() == 1 ? matches.iterator().next() : null;
    }

    private static void addIfMatchesYearMonth(Set<String> out, String targetYearMonth, int year, int month, int day) {
        if (month < 1 || month > 12 || day < 1 || day > 31) {
            return;
        }
        String formatted = Utils.formatDate(year, month, day);
        if (formatted != null && formatted.startsWith(targetYearMonth + "-")) {
            out.add(formatted);
        }
    }

    public static String toIsoDate(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().replaceAll("\\s+", " ");
        if (value.isEmpty()) {
            return null;
        }
        String full = extractFullIsoDate(value);
        if (full != null) {
            return full;
        }
        Matcher westernJp = RegexConstants.Dates.WESTERN_JP_YMD_PATTERN.matcher(value);
        if (westernJp.find()) {
            int day = westernJp.group(3) != null ? Integer.parseInt(westernJp.group(3)) : 1;
            return Utils.formatDate(
                    Integer.parseInt(westernJp.group(1)),
                    Integer.parseInt(westernJp.group(2)),
                    day
            );
        }
        Matcher reiwaJp = RegexConstants.Dates.REIWA_YMD_PATTERN.matcher(value);
        if (reiwaJp.find()) {
            int day = reiwaJp.group(3) != null ? Integer.parseInt(reiwaJp.group(3)) : 1;
            return Utils.formatDate(
                    2018 + Integer.parseInt(reiwaJp.group(1)),
                    Integer.parseInt(reiwaJp.group(2)),
                    day
            );
        }
        Matcher yearMonth = RegexConstants.Dates.YEAR_MONTH_ISO_PATTERN.matcher(value);
        if (yearMonth.matches()) {
            return Utils.formatDate(
                    Integer.parseInt(yearMonth.group(1)),
                    Integer.parseInt(yearMonth.group(2)),
                    1
            );
        }
        Matcher yearMonthNumeric = RegexConstants.Dates.YEAR_MONTH_NUMERIC_PATTERN.matcher(value);
        if (yearMonthNumeric.matches()) {
            return Utils.formatDate(
                    Integer.parseInt(yearMonthNumeric.group(1)),
                    Integer.parseInt(yearMonthNumeric.group(2)),
                    1
            );
        }
        Matcher monthYear = RegexConstants.Dates.MONTH_YEAR_NUMERIC_PATTERN.matcher(value);
        if (monthYear.matches()) {
            return Utils.formatDate(
                    Integer.parseInt(monthYear.group(2)),
                    Integer.parseInt(monthYear.group(1)),
                    1
            );
        }
        Matcher namedMonthYear = NAMED_MONTH_YEAR_FLEX_PATTERN.matcher(value);
        if (namedMonthYear.matches()) {
            Integer month = monthNumber(namedMonthYear.group(1));
            if (month != null) {
                return Utils.formatDate(Integer.parseInt(namedMonthYear.group(2)), month, 1);
            }
        }
        Matcher yearNamedMonth = YEAR_NAMED_MONTH_FLEX_PATTERN.matcher(value);
        if (yearNamedMonth.matches()) {
            Integer month = monthNumber(yearNamedMonth.group(2));
            if (month != null) {
                return Utils.formatDate(Integer.parseInt(yearNamedMonth.group(1)), month, 1);
            }
        }
        return value;
    }

    private static Integer monthNumber(String monthToken) {
        if (monthToken == null || monthToken.isEmpty()) {
            return null;
        }
        String key = monthToken.toLowerCase(Locale.ROOT);
        if (key.startsWith("jan")) {
            return 1;
        }
        if (key.startsWith("feb")) {
            return 2;
        }
        if (key.startsWith("mar")) {
            return 3;
        }
        if (key.startsWith("apr")) {
            return 4;
        }
        if (key.equals("may")) {
            return 5;
        }
        if (key.startsWith("jun")) {
            return 6;
        }
        if (key.startsWith("jul")) {
            return 7;
        }
        if (key.startsWith("aug")) {
            return 8;
        }
        if (key.startsWith("sep")) {
            return 9;
        }
        if (key.startsWith("oct")) {
            return 10;
        }
        if (key.startsWith("nov")) {
            return 11;
        }
        if (key.startsWith("dec")) {
            return 12;
        }
        return null;
    }

    public static String toSlashDate(String raw) {
        String iso = toIsoDate(raw);
        if (iso != null && iso.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return iso.replace('-', '/');
        }
        return iso;
    }

    public static String toIsoMonth(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        Matcher isoDateTime = RegexConstants.Dates.ISO_DATE_TIME_PATTERN.matcher(value);
        if (isoDateTime.matches()) {
            return isoDateTime.group(1).substring(0, 7);
        }
        Matcher iso = RegexConstants.Dates.ISO_DATE_PATTERN.matcher(value);
        if (iso.find()) {
            return iso.group().substring(0, 7);
        }
        Matcher yearMonthIso = RegexConstants.Dates.YEAR_MONTH_ISO_PATTERN.matcher(value);
        if (yearMonthIso.matches()) {
            return Utils.formatMonth(
                    Integer.parseInt(yearMonthIso.group(1)),
                    Integer.parseInt(yearMonthIso.group(2))
            );
        }
        Matcher yearMonth = RegexConstants.Dates.YEAR_MONTH_NUMERIC_PATTERN.matcher(value);
        if (yearMonth.matches()) {
            return Utils.formatMonth(
                    Integer.parseInt(yearMonth.group(1)),
                    Integer.parseInt(yearMonth.group(2))
            );
        }
        Matcher monthYear = RegexConstants.Dates.MONTH_YEAR_NUMERIC_PATTERN.matcher(value);
        if (monthYear.matches()) {
            return Utils.formatMonth(
                    Integer.parseInt(monthYear.group(2)),
                    Integer.parseInt(monthYear.group(1))
            );
        }
        Matcher yearMonthDay = RegexConstants.Dates.YEAR_MONTH_DAY_NUMERIC_PATTERN.matcher(value);
        if (yearMonthDay.matches()) {
            return Utils.formatMonth(
                    Integer.parseInt(yearMonthDay.group(1)),
                    Integer.parseInt(yearMonthDay.group(2))
            );
        }
        Matcher dayMonthYear = RegexConstants.Dates.DAY_MONTH_YEAR_NUMERIC_PATTERN.matcher(value);
        if (dayMonthYear.matches()) {
            return Utils.formatMonth(
                    Integer.parseInt(dayMonthYear.group(3)),
                    Integer.parseInt(dayMonthYear.group(2))
            );
        }
        String isoDate = toIsoDate(value);
        if (isoDate != null && isoDate.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return isoDate.substring(0, 7);
        }
        return PreShipmentParser.normalizeYearMonth(value);
    }
}
