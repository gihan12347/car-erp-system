package com.carsale.erp.importpipeline.service;

import com.carsale.erp.importpipeline.model.InspectionCertificate;
import com.carsale.erp.importpipeline.repository.InspectionCertificateRepository;
import com.carsale.erp.importpipeline.util.VehicleFacts;
import com.carsale.erp.shared.document.SheetDocumentStorageService;
import com.carsale.erp.shared.document.document.CertificateOfInspectionParser;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.carsale.erp.shared.utils.Utils;
import com.carsale.erp.shared.vehicle.Vehicle;
import com.carsale.erp.shared.vehicle.VehicleRepository;

@Service
@RequiredArgsConstructor
public class CertificateOfInspectionService {

    private final VehicleRepository vehicleRepository;
    private final InspectionCertificateRepository certificateRepository;
    private final SheetDocumentStorageService documentStorageService;

    public InspectionCertificate findByChassisNo(String chassisNo) {
        InspectionCertificate record = Utils.findByChassisNo(chassisNo, certificateRepository, this::normalizeInspectionDate);
        paint(record);
        return record;
    }

    public InspectionCertificate prepareForm(String chassisNo) {
        Vehicle vehicle = vehicleRepository.findById(chassisNo).orElse(null);
        if (vehicle == null) {
            return null;
        }
        InspectionCertificate record = certificateRepository.findById(chassisNo).orElse(null);
        if (record == null) {
            record = newBlank();
            record.setChassisNo(chassisNo);
            prefillFromVehicle(record, vehicle);
        } else {
            ensureInspectionDate(record);
        }
        VehicleFacts.paintCoi(record, vehicle);
        return record;
    }

    public InspectionCertificate newBlank() {
        InspectionCertificate record = new InspectionCertificate();
        ensureInspectionDate(record);
        return record;
    }

    private void ensureInspectionDate(InspectionCertificate record) {
        normalizeInspectionDate(record);
        if (record.getInspectionDate() == null || record.getInspectionDate().trim().isEmpty()) {
            record.setInspectionDate(java.time.LocalDate.now().format(
                    java.time.format.DateTimeFormatter.ofPattern("yyyy/MM/dd")));
        }
    }

    private void normalizeInspectionDate(InspectionCertificate record) {
        if (record == null || record.getInspectionDate() == null) {
            return;
        }
        String normalized = CertificateOfInspectionParser.toSlashDate(record.getInspectionDate());
        if (normalized != null && normalized.matches("\\d{4}/\\d{2}/\\d{2}")) {
            record.setInspectionDate(normalized);
        }
    }

    public boolean hasCertificate(String chassisNo) {
        InspectionCertificate record = findByChassisNo(chassisNo);
        return record != null
                && record.getDocumentStoredName() != null
                && !record.getDocumentStoredName().trim().isEmpty();
    }

    @Transactional
    public InspectionCertificate save(InspectionCertificate incoming) {
        if (incoming == null || incoming.getChassisNo() == null || incoming.getChassisNo().trim().isEmpty()) {
            throw new IllegalArgumentException("Chassis number is required.");
        }

        Vehicle vehicle = vehicleRepository.findById(incoming.getChassisNo().trim())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Vehicle not found for chassis " + incoming.getChassisNo()));

        InspectionCertificate existing = certificateRepository.findById(incoming.getChassisNo().trim()).orElse(null);
        if (existing != null) {
            keepStoredDocument(incoming, existing);
            if (incoming.getDocumentStoredName() != null
                    && existing.getDocumentStoredName() != null
                    && !existing.getDocumentStoredName().equals(incoming.getDocumentStoredName())) {
                documentStorageService.deleteCoiIfExists(existing.getDocumentStoredName());
            }
            copyFields(incoming, existing);
        } else {
            existing = incoming;
            existing.setChassisNo(incoming.getChassisNo().trim());
        }
        VehicleFacts.captureCoi(vehicle, incoming);
        InspectionCertificate saved = certificateRepository.save(existing);
        vehicleRepository.save(vehicle);
        return saved;
    }

    private void keepStoredDocument(InspectionCertificate incoming, InspectionCertificate existing) {
        if (incoming.getDocumentStoredName() != null && !incoming.getDocumentStoredName().trim().isEmpty()) {
            return;
        }
        incoming.setDocumentStoredName(existing.getDocumentStoredName());
        incoming.setDocumentOriginalName(existing.getDocumentOriginalName());
        incoming.setDocumentContentType(existing.getDocumentContentType());
    }

    private void paint(InspectionCertificate record) {
        if (record == null || record.getChassisNo() == null || record.getChassisNo().trim().isEmpty()) {
            return;
        }
        vehicleRepository.findById(record.getChassisNo().trim())
                .ifPresent(vehicle -> VehicleFacts.paintCoi(record, vehicle));
    }

    private void prefillFromVehicle(InspectionCertificate record, Vehicle vehicle) {
        setIfBlank(record.getChassisVin(), record::setChassisVin, vehicle.getChassisNo());
        setIfBlank(record.getInspectedMileage(), record::setInspectedMileage, vehicle.getMileage());
    }

    private static void setIfPresent(java.util.function.Consumer<String> setter, String value) {
        if (value == null || value.trim().isEmpty()) {
            return;
        }
        setter.accept(value.trim());
    }

    private static void setIfBlank(String current, java.util.function.Consumer<String> setter, String value) {
        if (current != null && !current.trim().isEmpty()) {
            return;
        }
        setIfPresent(setter, value);
    }

    private void copyFields(InspectionCertificate source, InspectionCertificate target) {
        target.setCertificateNo(source.getCertificateNo());
        target.setInspectionBranch(source.getInspectionBranch());
        target.setMake(source.getMake());
        target.setModel(source.getModel());
        target.setEngineCapacity(source.getEngineCapacity());
        target.setFirstRegistration(source.getFirstRegistration());
        target.setFuelType(source.getFuelType());
        target.setExteriorColour(source.getExteriorColour());
        target.setSeatingCapacity(source.getSeatingCapacity());
        target.setLengthCm(source.getLengthCm());
        target.setWidthCm(source.getWidthCm());
        target.setHeightCm(source.getHeightCm());
        target.setGrade(source.getGrade());
        target.setChassisVin(source.getChassisVin());
        target.setEngineNo(source.getEngineNo());
        target.setInspectedMileage(source.getInspectedMileage());
        target.setInspectionDate(source.getInspectionDate());
        target.setRemarks(source.getRemarks());
        target.setOcrText(source.getOcrText());
        target.setDocumentOriginalName(source.getDocumentOriginalName());
        target.setDocumentStoredName(source.getDocumentStoredName());
        target.setDocumentContentType(source.getDocumentContentType());
    }
}
