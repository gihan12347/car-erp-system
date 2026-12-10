package com.carsale.erp.importpipeline.service;

import com.carsale.erp.importpipeline.model.GradeSearch;
import com.carsale.erp.importpipeline.repository.GradeSearchRepository;
import com.carsale.erp.importpipeline.util.VehicleFacts;
import com.carsale.erp.shared.document.SheetDocumentStorageService;
import com.carsale.erp.shared.utils.Utils;
import com.carsale.erp.shared.vehicle.Vehicle;
import com.carsale.erp.shared.vehicle.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GradeSearchService {

    private final VehicleRepository vehicleRepository;
    private final GradeSearchRepository gradeSearchRepository;
    private final SheetDocumentStorageService documentStorageService;

    public GradeSearch findByChassisNo(String chassisNo) {
        GradeSearch record = Utils.findByChassisNo(chassisNo, gradeSearchRepository, null);
        paint(record);
        return record;
    }

    public GradeSearch prepareForm(String chassisNo) {
        Vehicle vehicle = vehicleRepository.findById(chassisNo).orElse(null);
        if (vehicle == null) {
            return null;
        }
        GradeSearch record = gradeSearchRepository.findById(chassisNo).orElse(null);
        if (record == null) {
            record = new GradeSearch();
            record.setChassisNo(chassisNo);
            record.setChassisNumber(vehicle.getChassisNo());
        }
        VehicleFacts.paintGrade(record, vehicle);
        return record;
    }

    public boolean hasDocument(String chassisNo) {
        GradeSearch record = findByChassisNo(chassisNo);
        return record != null
                && record.getDocumentStoredName() != null
                && !record.getDocumentStoredName().trim().isEmpty();
    }

    @Transactional
    public GradeSearch save(GradeSearch incoming) {
        if (incoming == null || incoming.getChassisNo() == null || incoming.getChassisNo().trim().isEmpty()) {
            throw new IllegalArgumentException("Chassis number is required.");
        }

        String chassisNo = incoming.getChassisNo().trim();
        Vehicle vehicle = vehicleRepository.findById(chassisNo)
                .orElseThrow(() -> new IllegalArgumentException("Vehicle not found for chassis " + chassisNo));

        GradeSearch existing = gradeSearchRepository.findById(chassisNo).orElse(null);
        if (existing != null) {
            keepStoredDocument(incoming, existing);
            if (incoming.getDocumentStoredName() != null
                    && existing.getDocumentStoredName() != null
                    && !existing.getDocumentStoredName().equals(incoming.getDocumentStoredName())) {
                documentStorageService.deleteGradeSearchIfExists(existing.getDocumentStoredName());
            }
            copyFields(incoming, existing);
        } else {
            existing = incoming;
            existing.setChassisNo(chassisNo);
        }
        VehicleFacts.captureGrade(vehicle, incoming);
        GradeSearch saved = gradeSearchRepository.save(existing);
        vehicleRepository.save(vehicle);
        return saved;
    }

    private void paint(GradeSearch record) {
        if (record == null || record.getChassisNo() == null || record.getChassisNo().trim().isEmpty()) {
            return;
        }
        vehicleRepository.findById(record.getChassisNo().trim())
                .ifPresent(vehicle -> VehicleFacts.paintGrade(record, vehicle));
    }

    private void keepStoredDocument(GradeSearch incoming, GradeSearch existing) {
        if (incoming.getDocumentStoredName() != null && !incoming.getDocumentStoredName().trim().isEmpty()) {
            return;
        }
        incoming.setDocumentStoredName(existing.getDocumentStoredName());
        incoming.setDocumentOriginalName(existing.getDocumentOriginalName());
        incoming.setDocumentContentType(existing.getDocumentContentType());
    }

    private void copyFields(GradeSearch source, GradeSearch target) {
        target.setChassisNumber(source.getChassisNumber());
        target.setMake(source.getMake());
        target.setModel(source.getModel());
        target.setEngineCapacity(source.getEngineCapacity());
        target.setFuelType(source.getFuelType());
        target.setExteriorColour(source.getExteriorColour());
        target.setFirstRegistration(source.getFirstRegistration());
        target.setSeatingCapacity(source.getSeatingCapacity());
        target.setLengthCm(source.getLengthCm());
        target.setWidthCm(source.getWidthCm());
        target.setHeightCm(source.getHeightCm());
        target.setGrade(source.getGrade());
        target.setOcrText(source.getOcrText());
        target.setDocumentOriginalName(source.getDocumentOriginalName());
        target.setDocumentStoredName(source.getDocumentStoredName());
        target.setDocumentContentType(source.getDocumentContentType());
    }
}
