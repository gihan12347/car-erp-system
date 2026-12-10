package com.carsale.erp.importpipeline.util;

import java.util.function.Consumer;

import com.carsale.erp.customspipeline.model.CustomsDocument;
import com.carsale.erp.importpipeline.model.ExportCertificate;
import com.carsale.erp.importpipeline.model.GradeSearch;
import com.carsale.erp.importpipeline.model.InspectionCertificate;
import com.carsale.erp.importpipeline.model.PreShipmentInspection;
import com.carsale.erp.shared.vehicle.Vehicle;

/**
 * Make, model, engine capacity, fuel, exterior colour, first registration,
 * seating capacity, length, width, height, and grade live on the vehicle.
 * Import documents read those values and can replace them.
 */
public final class VehicleFacts {

    private VehicleFacts() {
    }

    public static void assign(
            Vehicle vehicle,
            String make,
            String model,
            String engineCapacity,
            String fuel,
            String colour,
            String firstRegistration,
            String seatingCapacity,
            String length,
            String width,
            String height,
            String grade
    ) {
        set(vehicle::setMake, make, 80);
        set(vehicle::setModel, model, 80);
        set(vehicle::setEngineSize, engineCapacity, 40);
        set(vehicle::setFuel, fuel, 40);
        set(vehicle::setColor, colour, 40);
        set(vehicle::setYear, firstRegistration, 40);
        set(vehicle::setSeats, seatingCapacity, 20);
        set(vehicle::setLengthCm, length, 10);
        set(vehicle::setWidthCm, width, 10);
        set(vehicle::setHeightCm, height, 10);
        set(vehicle::setGrade, grade, 80);
    }

    public static void paintPreship(PreShipmentInspection record, Vehicle vehicle) {
        record.setMake(vehicle.getMake());
        record.setModel(vehicle.getModel());
        record.setEngineCapacity(vehicle.getEngineSize());
        record.setFuelType(vehicle.getFuel());
        record.setBodyColour(vehicle.getColor());
        record.setFirstRegistration(vehicle.getYear());
    }

    public static void capturePreship(Vehicle vehicle, PreShipmentInspection record) {
        assign(vehicle,
                record.getMake(), record.getModel(), record.getEngineCapacity(), record.getFuelType(),
                record.getBodyColour(), record.getFirstRegistration(), null,
                null, null, null, null);
    }

    public static void paintCoi(InspectionCertificate record, Vehicle vehicle) {
        record.setMake(vehicle.getMake());
        record.setModel(vehicle.getModel());
        record.setEngineCapacity(vehicle.getEngineSize());
        record.setFirstRegistration(vehicle.getYear());
    }

    public static void captureCoi(Vehicle vehicle, InspectionCertificate record) {
        assign(vehicle,
                record.getMake(), record.getModel(), record.getEngineCapacity(), null,
                null, record.getFirstRegistration(), null,
                null, null, null, null);
    }

    public static void paintExport(ExportCertificate record, Vehicle vehicle) {
        record.setEngineCapacity(vehicle.getEngineSize());
        record.setFuelType(vehicle.getFuel());
        record.setFirstRegDate(vehicle.getYear());
        record.setSeatingCapacity(vehicle.getSeats());
        record.setLengthCm(vehicle.getLengthCm());
        record.setWidthCm(vehicle.getWidthCm());
        record.setHeightCm(vehicle.getHeightCm());
    }

    public static void captureExport(Vehicle vehicle, ExportCertificate record) {
        assign(vehicle,
                null, null, record.getEngineCapacity(), record.getFuelType(),
                null, record.getFirstRegDate(), record.getSeatingCapacity(),
                record.getLengthCm(), record.getWidthCm(), record.getHeightCm(), null);
    }

    public static void paintGrade(GradeSearch record, Vehicle vehicle) {
        record.setGrade(vehicle.getGrade());
    }

    public static void captureGrade(Vehicle vehicle, GradeSearch record) {
        assign(vehicle,
                null, null, null, null,
                null, null, null,
                null, null, null, record.getGrade());
    }

    public static void paintOdometer(CustomsDocument record, Vehicle vehicle) {
        record.setJevicMake(vehicle.getMake());
        record.setJevicModel(vehicle.getModel());
    }

    public static void captureOdometer(Vehicle vehicle, CustomsDocument record) {
        assign(vehicle,
                record.getJevicMake(), record.getJevicModel(), null,
                null, null, null,
                null, null, null,
                null, null);
    }

    private static void set(Consumer<String> setter, String value, int maxLength) {
        if (value == null) {
            return;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        if (trimmed.length() > maxLength) {
            trimmed = trimmed.substring(0, maxLength);
        }
        setter.accept(trimmed);
    }
}
