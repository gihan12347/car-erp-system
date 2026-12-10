package com.carsale.erp.shared.vehicle;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.carsale.erp.shared.regex.RegexConstants;

final class VehicleFieldNormalizer {

    private static final Pattern YEAR_PATTERN = Pattern.compile("(?:19|20)\\d{2}");
    private static final Pattern KW_PER_LITRE = Pattern.compile("(?i)(\\d+(?:\\.\\d+)?)\\s*k\\s*w\\s*/\\s*l");
    private static final Pattern LITRE_UNIT = Pattern.compile("(?i)(\\d+(?:\\.\\d+)?)\\s*(?:litres?|liters?|ℓ|l)\\b");

    private VehicleFieldNormalizer() {
    }

    static String displayYear(String value) {
        String trimmed = trimTo(value, 40);
        if (trimmed == null) {
            return null;
        }
        Matcher matcher = YEAR_PATTERN.matcher(trimmed);
        if (matcher.find()) {
            return matcher.group();
        }
        return trimmed;
    }

    /** Litres such as 0.65KW/L are shown as cubic centimetres (0.65 × 1000 = 650cc). */
    static String displayEngineCc(String value) {
        String trimmed = trimTo(value, 40);
        if (trimmed == null) {
            return null;
        }
        String compact = trimmed.replace(" ", "").replace(",", "");
        if (compact.toLowerCase(Locale.ROOT).contains("cc")) {
            String digits = compact.replaceAll("[^0-9]", "");
            return digits.isEmpty() ? trimmed : digits.replaceFirst("^0+(?=\\d)", "") + "cc";
        }
        Matcher kw = KW_PER_LITRE.matcher(trimmed);
        if (kw.find()) {
            return litresToCc(kw.group(1));
        }
        Matcher litre = LITRE_UNIT.matcher(trimmed);
        if (litre.find()) {
            return litresToCc(litre.group(1));
        }
        Matcher number = Pattern.compile("(\\d+(?:\\.\\d+)?)").matcher(compact);
        if (number.find()) {
            String token = number.group(1);
            double parsed = Double.parseDouble(token);
            if (token.contains(".") && parsed > 0 && parsed < 20) {
                return litresToCc(token);
            }
            if (!token.contains(".") && parsed >= 50) {
                return Math.round(parsed) + "cc";
            }
        }
        return trimmed;
    }

    private static String litresToCc(String litres) {
        return Math.round(Double.parseDouble(litres) * 1000d) + "cc";
    }

    static void normalize(Vehicle vehicle) {
        if (vehicle == null) {
            return;
        }
        vehicle.setStockNo(trimTo(vehicle.getStockNo(), 20));
        vehicle.setMake(trimTo(vehicle.getMake(), 80));
        vehicle.setModel(trimTo(vehicle.getModel(), 80));
        vehicle.setGrade(trimTo(vehicle.getGrade(), 80));
        vehicle.setModelCode(trimTo(vehicle.getModelCode(), 40));
        vehicle.setYear(normalizeFirstRegistration(vehicle.getYear()));
        vehicle.setChassisNo(trimTo(vehicle.getChassisNo(), 40));
        vehicle.setMileage(trimTo(vehicle.getMileage(), 40));
        vehicle.setColor(trimTo(vehicle.getColor(), 40));
        vehicle.setEngineSize(trimTo(vehicle.getEngineSize(), 40));
        vehicle.setTransmission(displayTransmission(vehicle.getTransmission()));
        vehicle.setFuel(trimTo(vehicle.getFuel(), 40));
        vehicle.setDoors(trimTo(vehicle.getDoors(), 10));
        vehicle.setSeats(trimTo(vehicle.getSeats(), 20));
        vehicle.setAuctionHouse(trimTo(vehicle.getAuctionHouse(), 80));
        vehicle.setLotNo(trimTo(vehicle.getLotNo(), 40));
        vehicle.setAuctionGrade(trimTo(vehicle.getAuctionGrade(), 20));
        vehicle.setInspection(trimTo(vehicle.getInspection(), 40));
        vehicle.setRegistrationMonth(trimTo(vehicle.getRegistrationMonth(), 10));
        vehicle.setExteriorGrade(trimTo(vehicle.getExteriorGrade(), 10));
        vehicle.setInteriorGrade(trimTo(vehicle.getInteriorGrade(), 10));
        vehicle.setBodyStyle(trimTo(vehicle.getBodyStyle(), 40));
        vehicle.setHistory(trimTo(vehicle.getHistory(), 40));
        vehicle.setColorCode(trimTo(vehicle.getColorCode(), 20));
        vehicle.setAcType(trimTo(vehicle.getAcType(), 40));
        vehicle.setLengthCm(trimTo(vehicle.getLengthCm(), 20));
        vehicle.setWidthCm(trimTo(vehicle.getWidthCm(), 20));
        vehicle.setHeightCm(trimTo(vehicle.getHeightCm(), 20));
        vehicle.setNotes(trimTo(vehicle.getNotes(), 2000));
        vehicle.setSheetOriginalName(trimTo(vehicle.getSheetOriginalName(), 255));
        vehicle.setSheetStoredName(trimTo(vehicle.getSheetStoredName(), 120));
        vehicle.setSheetContentType(trimTo(vehicle.getSheetContentType(), 80));
    }

    static String displayTransmission(String value) {
        String trimmed = trimTo(value, 40);
        if (trimmed == null) {
            return null;
        }
        String compact = trimmed.toUpperCase()
                .replace(" ", "")
                .replace("-", "")
                .replace("/", "")
                .replace(".", "");
        if ("AUTOMATIC".equals(compact) || "AUTO".equals(compact)) {
            return "Automatic";
        }
        if ("MANUAL".equals(compact)) {
            return "Manual";
        }
        if (trimmed.contains("マニュアル") || trimmed.contains("手動")) {
            return "Manual";
        }
        if (trimmed.contains("オート") || trimmed.contains("自動") || trimmed.contains("無段")) {
            return "Automatic";
        }
        if (compact.contains("CVT") || compact.contains("IAT") || compact.contains("FAT")
                || compact.contains("DCT") || compact.contains("DSG") || compact.contains("AMT")
                || compact.contains("SAT") || compact.equals("AT") || compact.endsWith("AT")
                || compact.contains("AUTO")) {
            return "Automatic";
        }
        if (compact.equals("MT") || compact.endsWith("MT")) {
            return "Manual";
        }
        return trimmed;
    }

    private static String normalizeFirstRegistration(String value) {
        String trimmed = trimTo(value, 40);
        if (trimmed == null) {
            return null;
        }
        // If OCR pasted a long header line, keep only a plausible registration snippet.
        if (trimmed.length() > 24) {
            Matcher monthYear = RegexConstants.Dates.MONTH_FULL_YEAR_PATTERN.matcher(trimmed);
            if (monthYear.find()) {
                return monthYear.group();
            }
            Matcher yearOnly = RegexConstants.Dates.YEAR_WORD_PATTERN.matcher(trimmed);
            if (yearOnly.find()) {
                return yearOnly.group();
            }
            return trimmed.substring(0, 40);
        }
        return trimmed;
    }

    private static String trimTo(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() <= maxLength) {
            return trimmed;
        }
        return trimmed.substring(0, maxLength);
    }
}
