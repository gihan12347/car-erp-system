package com.carsale.erp.config;

import lombok.RequiredArgsConstructor;
import java.util.List;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.carsale.erp.shared.pipeline.FlowPipeline;
import com.carsale.erp.shared.regex.RegexConstants;

/**
 * Hibernate ddl-auto does not always add or widen columns on existing tables.
 */
@Component
@Order(1)
@Slf4j
@RequiredArgsConstructor
public class DatabaseSchemaUpdater implements CommandLineRunner {


    private final JdbcTemplate jdbcTemplate;


    @Override
    public void run(String... args) {
        widenColumn();
        createClearanceAssessmentTable();
        createClearanceJevicInspectionsTable();
        createClearanceWorkingSheetsTable();
        createClearanceBillsOfLadingTable();
        createClearanceChargeAdvicesTable();
        createPipelineFlowsTable();
        seedPipelineFlows();
        createPipelineStagesTable();
        migratePipelineStagesToFlowId();
        ensurePipelineStagesFlowForeignKey();
        addPipelineStageEnabledColumn();
        createEquipmentInspectionsTable();
        createInspectionCertificatesTable();
        createStandardsCertificatesTable();
        addStandardsCertificateColumns();
        addVehicleSkippedStagesColumn();
        addVehicleIntakeColumn();
        addVehicleSelectedPipelinesColumn();
        createExportCertificatesTable();
        addExportCertificateColumns();
        createGradeSearchesTable();
        createVehiclePhotosTable();
        createInspectionItemsTable();
        createYardBaysTable();
        addYardBayConfigColumns();
        createSaleLocationsTable();
        addSaleListingSaleColumns();
        addSaleListingAssignmentCompleteColumn();
        addSaleListingBuyerColumns();
        addSaleListingActualPriceColumn();
        addCustomerIdBackColumns();
        createVehicleRegistrationsTable();
        createVehicleInspectionsTable();
        createVehicleInspectionLinesTable();
        addWorkshopJobInspectionItemKey();
        addClearanceInvoiceOtherColumn();
        createAppSettingsTable();
        createVehicleShareLinksTable();
        createVehicleExtraCostsTable();
        addVehicleHiddenShareFeaturesColumn();
        keepCommonVehicleDetailsOnVehicle();
    }

    private void addVehicleHiddenShareFeaturesColumn() {
        if (hasTableColumn("vehicles", "hidden_share_features")) {
            return;
        }
        try {
            jdbcTemplate.execute("ALTER TABLE vehicles ADD COLUMN hidden_share_features TEXT NULL");
            log.info("Added vehicles.hidden_share_features");
        } catch (Exception ex) {
            log.warn("Could not add vehicles.hidden_share_features: {}", ex.getMessage());
        }
    }

    private void addClearanceInvoiceOtherColumn() {
        try {
            if (hasTableColumn("clearance_documents", "invoice_other")) {
                return;
            }
            jdbcTemplate.execute(
                    "ALTER TABLE clearance_documents ADD COLUMN invoice_other TEXT NULL"
            );
            log.info("Added clearance_documents.invoice_other");
        } catch (Exception ex) {
            log.warn("Could not add clearance_documents.invoice_other: {}", ex.getMessage());
        }
    }

    private void createInspectionItemsTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS inspection_items ("
                            + "id BIGINT NOT NULL AUTO_INCREMENT, "
                            + "item_key VARCHAR(80) NOT NULL, "
                            + "title VARCHAR(160) NOT NULL, "
                            + "sort_order INT NOT NULL, "
                            + "active TINYINT(1) NOT NULL DEFAULT 1, "
                            + "PRIMARY KEY (id), "
                            + "UNIQUE KEY uk_inspection_items_key (item_key)"
                            + ")"
            );
            log.info("Verified table inspection_items");
        } catch (Exception ex) {
            log.warn("Could not create inspection_items: {}", ex.getMessage());
        }
    }

    private void createYardBaysTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS yard_bays ("
                            + "id BIGINT NOT NULL AUTO_INCREMENT, "
                            + "bay_code VARCHAR(40) NOT NULL, "
                            + "yard_name VARCHAR(80) NOT NULL, "
                            + "capacity INT NOT NULL DEFAULT 1, "
                            + "section VARCHAR(80) NOT NULL, "
                            + "notes VARCHAR(160), "
                            + "sort_order INT NOT NULL, "
                            + "active TINYINT(1) NOT NULL DEFAULT 1, "
                            + "PRIMARY KEY (id), "
                            + "UNIQUE KEY uk_yard_bays_code (bay_code)"
                            + ")"
            );
            log.info("Verified table yard_bays");
        } catch (Exception ex) {
            log.warn("Could not create yard_bays: {}", ex.getMessage());
        }
    }

    private void addYardBayConfigColumns() {
        addYardBayColumn(
                "yard_name",
                "ALTER TABLE yard_bays ADD COLUMN yard_name VARCHAR(80) NOT NULL DEFAULT ''"
        );
        addYardBayColumn(
                "capacity",
                "ALTER TABLE yard_bays ADD COLUMN capacity INT NOT NULL DEFAULT 1"
        );
        try {
            jdbcTemplate.update(
                    "UPDATE yard_bays SET yard_name = section "
                            + "WHERE (yard_name IS NULL OR TRIM(yard_name) = '') "
                            + "AND section IS NOT NULL AND TRIM(section) <> ''"
            );
            jdbcTemplate.update(
                    "UPDATE yard_bays SET yard_name = bay_code "
                            + "WHERE yard_name IS NULL OR TRIM(yard_name) = ''"
            );
            jdbcTemplate.update("UPDATE yard_bays SET capacity = 1 WHERE capacity IS NULL OR capacity < 1");
        } catch (Exception ex) {
            log.warn("Could not backfill yard_bays name/capacity: {}", ex.getMessage());
        }
    }

    private void addYardBayColumn(String column, String sql) {
        if (hasTableColumn("yard_bays", column)) {
            return;
        }
        try {
            jdbcTemplate.execute(sql);
            log.info("Added yard_bays.{}", column);
        } catch (Exception ex) {
            log.warn("Could not add yard_bays.{}: {}", column, ex.getMessage());
        }
    }

    private void createSaleLocationsTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS sale_locations ("
                            + "id BIGINT NOT NULL AUTO_INCREMENT, "
                            + "sale_code VARCHAR(40) NOT NULL, "
                            + "sale_name VARCHAR(80), "
                            + "capacity INT NOT NULL DEFAULT 1, "
                            + "location_name VARCHAR(80) NOT NULL, "
                            + "sort_order INT NOT NULL, "
                            + "active TINYINT(1) NOT NULL DEFAULT 1, "
                            + "PRIMARY KEY (id), "
                            + "UNIQUE KEY uk_sale_locations_code (sale_code)"
                            + ")"
            );
            log.info("Verified table sale_locations");
        } catch (Exception ex) {
            log.warn("Could not create sale_locations: {}", ex.getMessage());
        }
    }

    private void addSaleListingSaleColumns() {
        addSaleListingColumn(
                "sale_code",
                "ALTER TABLE sale_listings ADD COLUMN sale_code VARCHAR(40) NULL"
        );
        addSaleListingColumn(
                "sale_location",
                "ALTER TABLE sale_listings ADD COLUMN sale_location VARCHAR(80) NULL"
        );
        addSaleListingColumn(
                "sold",
                "ALTER TABLE sale_listings ADD COLUMN sold TINYINT(1) NOT NULL DEFAULT 0"
        );
    }

    private void addSaleListingAssignmentCompleteColumn() {
        addSaleListingColumn(
                "assignment_complete",
                "ALTER TABLE sale_listings ADD COLUMN assignment_complete TINYINT(1) NOT NULL DEFAULT 0"
        );
        try {
            jdbcTemplate.execute(
                    "UPDATE sale_listings SET assignment_complete = 1 "
                            + "WHERE assignment_complete = 0 AND sale_code IS NOT NULL AND TRIM(sale_code) <> ''"
            );
        } catch (Exception ex) {
            log.warn("Could not backfill sale_listings.assignment_complete: {}", ex.getMessage());
        }
    }

    private void addSaleListingActualPriceColumn() {
        addSaleListingColumn(
                "actual_price",
                "ALTER TABLE sale_listings ADD COLUMN actual_price VARCHAR(40) NULL"
        );
        try {
            jdbcTemplate.execute(
                    "UPDATE sale_listings SET actual_price = asking_price "
                            + "WHERE (actual_price IS NULL OR TRIM(actual_price) = '') "
                            + "AND asking_price IS NOT NULL AND TRIM(asking_price) <> ''"
            );
        } catch (Exception ex) {
            log.warn("Could not backfill sale_listings.actual_price: {}", ex.getMessage());
        }
    }

    private void addSaleListingBuyerColumns() {
        addSaleListingColumn("buyer_full_name", "ALTER TABLE sale_listings ADD COLUMN buyer_full_name TEXT NULL");
        addSaleListingColumn("buyer_nic_no", "ALTER TABLE sale_listings ADD COLUMN buyer_nic_no VARCHAR(40) NULL");
        addSaleListingColumn("buyer_address", "ALTER TABLE sale_listings ADD COLUMN buyer_address TEXT NULL");
        addSaleListingColumn(
                "buyer_date_of_birth",
                "ALTER TABLE sale_listings ADD COLUMN buyer_date_of_birth VARCHAR(40) NULL"
        );
        addSaleListingColumn("buyer_gender", "ALTER TABLE sale_listings ADD COLUMN buyer_gender VARCHAR(40) NULL");
        addSaleListingColumn(
                "buyer_document_original_name",
                "ALTER TABLE sale_listings ADD COLUMN buyer_document_original_name VARCHAR(255) NULL"
        );
        addSaleListingColumn(
                "buyer_document_stored_name",
                "ALTER TABLE sale_listings ADD COLUMN buyer_document_stored_name VARCHAR(120) NULL"
        );
        addSaleListingColumn(
                "buyer_document_content_type",
                "ALTER TABLE sale_listings ADD COLUMN buyer_document_content_type VARCHAR(80) NULL"
        );
        addSaleListingColumn("buyer_ocr_text", "ALTER TABLE sale_listings ADD COLUMN buyer_ocr_text TEXT NULL");
        addSaleListingColumn(
                "buyer_back_document_original_name",
                "ALTER TABLE sale_listings ADD COLUMN buyer_back_document_original_name VARCHAR(255) NULL"
        );
        addSaleListingColumn(
                "buyer_back_document_stored_name",
                "ALTER TABLE sale_listings ADD COLUMN buyer_back_document_stored_name VARCHAR(120) NULL"
        );
        addSaleListingColumn(
                "buyer_back_document_content_type",
                "ALTER TABLE sale_listings ADD COLUMN buyer_back_document_content_type VARCHAR(80) NULL"
        );
        addSaleListingColumn(
                "buyer_back_ocr_text",
                "ALTER TABLE sale_listings ADD COLUMN buyer_back_ocr_text TEXT NULL"
        );
    }

    private void addCustomerIdBackColumns() {
        addCustomerColumn(
                "back_document_original_name",
                "ALTER TABLE customers ADD COLUMN back_document_original_name VARCHAR(255) NULL"
        );
        addCustomerColumn(
                "back_document_stored_name",
                "ALTER TABLE customers ADD COLUMN back_document_stored_name VARCHAR(120) NULL"
        );
        addCustomerColumn(
                "back_document_content_type",
                "ALTER TABLE customers ADD COLUMN back_document_content_type VARCHAR(80) NULL"
        );
        addCustomerColumn(
                "back_ocr_text",
                "ALTER TABLE customers ADD COLUMN back_ocr_text TEXT NULL"
        );
    }

    private void addCustomerColumn(String column, String sql) {
        if (hasTableColumn("customers", column)) {
            return;
        }
        try {
            jdbcTemplate.execute(sql);
            log.info("Added customers.{}", column);
        } catch (Exception ex) {
            log.warn("Could not add customers.{}: {}", column, ex.getMessage());
        }
    }

    private void addSaleListingColumn(String column, String sql) {
        if (hasTableColumn("sale_listings", column)) {
            return;
        }
        try {
            jdbcTemplate.execute(sql);
            log.info("Added sale_listings.{}", column);
        } catch (Exception ex) {
            log.warn("Could not add sale_listings.{}: {}", column, ex.getMessage());
        }
    }

    private void createVehicleRegistrationsTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS vehicle_registrations ("
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "registration_no VARCHAR(40), "
                            + "registered_owner VARCHAR(120), "
                            + "registered_date VARCHAR(40), "
                            + "rmv_office VARCHAR(80), "
                            + "file_no VARCHAR(40), "
                            + "revenue_license_no VARCHAR(40), "
                            + "revenue_license_expiry VARCHAR(40), "
                            + "insurance_company VARCHAR(80), "
                            + "insurance_policy_no VARCHAR(40), "
                            + "insurance_expiry VARCHAR(40), "
                            + "notes TEXT, "
                            + "completed TINYINT(1) NOT NULL DEFAULT 0, "
                            + "PRIMARY KEY (chassis_no)"
                            + ")"
            );
            log.info("Verified table vehicle_registrations");
        } catch (Exception ex) {
            log.warn("Could not create vehicle_registrations: {}", ex.getMessage());
        }
    }

    private void createVehicleInspectionsTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS vehicle_inspections ("
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "inspector VARCHAR(80), "
                            + "inspection_date VARCHAR(40), "
                            + "notes TEXT, "
                            + "completed TINYINT(1) NOT NULL DEFAULT 0, "
                            + "PRIMARY KEY (chassis_no)"
                            + ")"
            );
            log.info("Verified table vehicle_inspections");
        } catch (Exception ex) {
            log.warn("Could not create vehicle_inspections: {}", ex.getMessage());
        }
    }

    private void createVehicleInspectionLinesTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS vehicle_inspection_lines ("
                            + "id BIGINT NOT NULL AUTO_INCREMENT, "
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "item_key VARCHAR(80), "
                            + "item_title VARCHAR(160) NOT NULL, "
                            + "result VARCHAR(12), "
                            + "notes TEXT, "
                            + "sort_order INT NOT NULL, "
                            + "catalog_item TINYINT(1) NOT NULL DEFAULT 0, "
                            + "PRIMARY KEY (id), "
                            + "KEY idx_vehicle_inspection_lines_chassis (chassis_no), "
                            + "CONSTRAINT fk_vehicle_inspection_lines_record "
                            + "FOREIGN KEY (chassis_no) REFERENCES vehicle_inspections (chassis_no) "
                            + "ON DELETE CASCADE"
                            + ")"
            );
            log.info("Verified table vehicle_inspection_lines");
        } catch (Exception ex) {
            log.warn("Could not create vehicle_inspection_lines: {}", ex.getMessage());
        }
    }

    private void addWorkshopJobInspectionItemKey() {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS "
                            + "WHERE TABLE_SCHEMA = DATABASE() "
                            + "AND UPPER(TABLE_NAME) = UPPER('workshop_job_lines') "
                            + "AND UPPER(COLUMN_NAME) = UPPER('inspection_item_key')",
                    Integer.class
            );
            if (count != null && count > 0) {
                return;
            }
            jdbcTemplate.execute(
                    "ALTER TABLE workshop_job_lines ADD COLUMN inspection_item_key VARCHAR(80) NULL"
            );
            log.info("Added workshop_job_lines.inspection_item_key");
        } catch (Exception ex) {
            log.warn("Could not add workshop_job_lines.inspection_item_key: {}", ex.getMessage());
        }
    }

    private void createInspectionCertificatesTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS inspection_certificates ("
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "certificate_no TEXT, "
                            + "issue_date TEXT, "
                            + "inspection_branch TEXT, "
                            + "make TEXT, "
                            + "model TEXT, "
                            + "engine_capacity TEXT, "
                            + "first_registration TEXT, "
                            + "chassis_vin TEXT, "
                            + "engine_no TEXT, "
                            + "inspected_mileage TEXT, "
                            + "inspection_date TEXT, "
                            + "remarks TEXT, "
                            + "document_original_name VARCHAR(255), "
                            + "document_stored_name VARCHAR(120), "
                            + "document_content_type VARCHAR(80), "
                            + "ocr_text TEXT, "
                            + "PRIMARY KEY (chassis_no)"
                            + ") ENGINE=InnoDB ROW_FORMAT=DYNAMIC"
            );
            log.info("Verified table inspection_certificates");
        } catch (Exception ex) {
            log.warn("Could not create inspection_certificates: {}", ex.getMessage());
        }
    }

    private void createStandardsCertificatesTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS standards_certificates ("
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "schedule_type VARCHAR(8), "
                            + "certificate_no TEXT, "
                            + "emission_co TEXT, "
                            + "emission_nmhc TEXT, "
                            + "emission_nox TEXT, "
                            + "emission_pm TEXT, "
                            + "emission_hc TEXT, "
                            + "emission_hc_nox TEXT, "
                            + "emission_thc TEXT, "
                            + "emission_ch4 TEXT, "
                            + "emission_smoke TEXT, "
                            + "three_point_seat_belts TINYINT(1) NOT NULL DEFAULT 0, "
                            + "two_point_seat_belts TINYINT(1) NOT NULL DEFAULT 0, "
                            + "driver_airbag TINYINT(1) NOT NULL DEFAULT 0, "
                            + "passenger_airbag TINYINT(1) NOT NULL DEFAULT 0, "
                            + "abs_fitted TINYINT(1) NOT NULL DEFAULT 0, "
                            + "make TEXT, "
                            + "model TEXT, "
                            + "chassis_vin TEXT, "
                            + "place_of_inspection TEXT, "
                            + "inspection_date TEXT, "
                            + "remarks TEXT, "
                            + "document_original_name VARCHAR(255), "
                            + "document_stored_name VARCHAR(120), "
                            + "document_content_type VARCHAR(80), "
                            + "ocr_text TEXT, "
                            + "PRIMARY KEY (chassis_no)"
                            + ") ENGINE=InnoDB ROW_FORMAT=DYNAMIC"
            );
            log.info("Verified table standards_certificates");
        } catch (Exception ex) {
            log.warn("Could not create standards_certificates: {}", ex.getMessage());
        }
    }

    private void addVehicleIntakeColumn() {
        if (hasTableColumn("vehicles", "intake")) {
            return;
        }
        try {
            jdbcTemplate.execute("ALTER TABLE vehicles ADD COLUMN intake VARCHAR(32) NULL");
            log.info("Added vehicles.intake");
        } catch (Exception ex) {
            log.warn("Could not add vehicles.intake: {}", ex.getMessage());
        }
    }

    private void addVehicleSelectedPipelinesColumn() {
        if (hasTableColumn("vehicles", "selected_pipelines")) {
            return;
        }
        try {
            jdbcTemplate.execute("ALTER TABLE vehicles ADD COLUMN selected_pipelines VARCHAR(40) NULL");
            log.info("Added vehicles.selected_pipelines");
        } catch (Exception ex) {
            log.warn("Could not add vehicles.selected_pipelines: {}", ex.getMessage());
        }
    }

    private void addVehicleSkippedStagesColumn() {
        if (hasTableColumn("vehicles", "skipped_stages")) {
            return;
        }
        try {
            jdbcTemplate.execute("ALTER TABLE vehicles ADD COLUMN skipped_stages VARCHAR(255) NULL");
            log.info("Added vehicles.skipped_stages");
        } catch (Exception ex) {
            log.warn("Could not add vehicles.skipped_stages: {}", ex.getMessage());
        }
    }

    private void addStandardsCertificateColumns() {
        if (hasTableColumn("standards_certificates", "certificate_no")) {
            return;
        }
        try {
            jdbcTemplate.execute("ALTER TABLE standards_certificates ADD COLUMN certificate_no TEXT NULL");
            log.info("Added standards_certificates.certificate_no");
        } catch (Exception ex) {
            log.warn("Could not add standards_certificates.certificate_no: {}", ex.getMessage());
        }
    }

    private void createExportCertificatesTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS export_certificates ("
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "document_type VARCHAR(16), "
                            + "certificate_no TEXT, "
                            + "arrangement_no TEXT, "
                            + "issue_date TEXT, "
                            + "registration_no TEXT, "
                            + "registration_date TEXT, "
                            + "first_reg_date TEXT, "
                            + "chassis_vin TEXT, "
                            + "make TEXT, "
                            + "model TEXT, "
                            + "engine_model TEXT, "
                            + "vehicle_classification TEXT, "
                            + "use_type TEXT, "
                            + "purpose TEXT, "
                            + "body_type TEXT, "
                            + "seating_capacity TEXT, "
                            + "max_carry TEXT, "
                            + "weight_kg TEXT, "
                            + "gross_weight_kg TEXT, "
                            + "length_cm TEXT, "
                            + "width_cm TEXT, "
                            + "height_cm TEXT, "
                            + "engine_capacity TEXT, "
                            + "fuel_type TEXT, "
                            + "specification_no TEXT, "
                            + "classification_no TEXT, "
                            + "front_axle_weight TEXT, "
                            + "rear_axle_weight TEXT, "
                            + "fr_weight TEXT, "
                            + "rf_weight TEXT, "
                            + "user_name TEXT, "
                            + "user_address TEXT, "
                            + "owner_name TEXT, "
                            + "owner_address TEXT, "
                            + "locality_of_use TEXT, "
                            + "export_scheduled_date TEXT, "
                            + "director_general_land_transport_branch TEXT, "
                            + "remarks TEXT, "
                            + "document_original_name VARCHAR(255), "
                            + "document_stored_name VARCHAR(120), "
                            + "document_content_type VARCHAR(80), "
                            + "ocr_text TEXT, "
                            + "PRIMARY KEY (chassis_no)"
                            + ") ENGINE=InnoDB ROW_FORMAT=DYNAMIC"
            );
            log.info("Verified table export_certificates");
        } catch (Exception ex) {
            log.warn("Could not create export_certificates: {}", ex.getMessage());
        }
    }

    private void addExportCertificateColumns() {
        addExportCertificateColumn(
                "director_general_land_transport_branch",
                "ALTER TABLE export_certificates ADD COLUMN director_general_land_transport_branch TEXT NULL"
        );
    }

    private void addExportCertificateColumn(String column, String sql) {
        if (hasTableColumn("export_certificates", column)) {
            return;
        }
        try {
            jdbcTemplate.execute(sql);
            log.info("Added export_certificates.{}", column);
        } catch (Exception ex) {
            log.warn("Could not add export_certificates.{}: {}", column, ex.getMessage());
        }
    }

    private void createGradeSearchesTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS grade_searches ("
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "chassis_number TEXT, "
                            + "grade TEXT, "
                            + "document_original_name VARCHAR(255), "
                            + "document_stored_name VARCHAR(120), "
                            + "document_content_type VARCHAR(80), "
                            + "ocr_text TEXT, "
                            + "PRIMARY KEY (chassis_no)"
                            + ") ENGINE=InnoDB ROW_FORMAT=DYNAMIC"
            );
            log.info("Verified table grade_searches");
        } catch (Exception ex) {
            log.warn("Could not create grade_searches: {}", ex.getMessage());
        }
    }

    private void createVehiclePhotosTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS vehicle_photos ("
                            + "id BIGINT NOT NULL AUTO_INCREMENT, "
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "sort_order INT NOT NULL, "
                            + "original_name VARCHAR(255), "
                            + "stored_name VARCHAR(120), "
                            + "content_type VARCHAR(80), "
                            + "PRIMARY KEY (id), "
                            + "KEY idx_vehicle_photos_chassis (chassis_no)"
                            + ") ENGINE=InnoDB ROW_FORMAT=DYNAMIC"
            );
            log.info("Verified table vehicle_photos");
        } catch (Exception ex) {
            log.warn("Could not create vehicle_photos: {}", ex.getMessage());
        }
    }

    private void createEquipmentInspectionsTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS equipment_inspections ("
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "sunroof VARCHAR(20), moon_roof VARCHAR(20), cigarette_lighter VARCHAR(20), "
                            + "power_steering VARCHAR(20), power_windows VARCHAR(20), central_locking VARCHAR(20), "
                            + "leather_seats VARCHAR(20), revolving_seat VARCHAR(20), seat_power VARCHAR(20), "
                            + "seat_memory_massager VARCHAR(20), camera VARCHAR(20), air_conditioning VARCHAR(20), "
                            + "air_pure_filter VARCHAR(20), navigation VARCHAR(20), tv VARCHAR(20), "
                            + "radio_cassette VARCHAR(20), cd VARCHAR(20), md VARCHAR(20), cd_changer VARCHAR(20), "
                            + "usb_link VARCHAR(20), rear_speakers VARCHAR(20), floor_mats VARCHAR(20), "
                            + "multifunction_steering_wheel VARCHAR(20), power_shutters VARCHAR(20), parking_sensor VARCHAR(20), "
                            + "bull_bars_grill_guard VARCHAR(20), rear_tyre_rack VARCHAR(20), rear_wipers VARCHAR(20), "
                            + "roof_rail VARCHAR(20), hood_roof_rack VARCHAR(20), body_kit_front VARCHAR(20), "
                            + "body_kit_side VARCHAR(20), body_kit_rear VARCHAR(20), alloy_wheels VARCHAR(20), "
                            + "radio_antenna VARCHAR(20), high_mount_stop_light VARCHAR(20), bumpers VARCHAR(20), "
                            + "door_visor VARCHAR(20), mud_guard_tyre_flaps VARCHAR(20), wheel_cover_hub_caps VARCHAR(20), "
                            + "side_sliding_windows VARCHAR(20), side_steps VARCHAR(20), roll_bars VARCHAR(20), "
                            + "solar_power VARCHAR(20), rear_protector_bar VARCHAR(20), rear_spare_tyre_cover VARCHAR(20), "
                            + "fog_lights VARCHAR(20), fender_mirror VARCHAR(20), power_mirror VARCHAR(20), "
                            + "winch VARCHAR(20), power_door VARCHAR(20), rear_cargo_bed_cover VARCHAR(20), "
                            + "canopy VARCHAR(20), truck_cab_type VARCHAR(20), truck_trailer_type VARCHAR(20), "
                            + "truck_bed_liner VARCHAR(20), truck_crane VARCHAR(20), truck_electric_curtain VARCHAR(20), "
                            + "truck_freezer_unit VARCHAR(20), drivers_airbag VARCHAR(20), passenger_airbag VARCHAR(20), "
                            + "abs_braking_system VARCHAR(20), handicap_options VARCHAR(20), tyre_wrench VARCHAR(20), "
                            + "jack VARCHAR(20), charging_cable VARCHAR(20), puncture_kit VARCHAR(20), "
                            + "ocr_text TEXT, "
                            + "document_original_name VARCHAR(255), "
                            + "document_stored_name VARCHAR(120), "
                            + "document_content_type VARCHAR(80), "
                            + "PRIMARY KEY (chassis_no)"
                            + ") ENGINE=InnoDB ROW_FORMAT=DYNAMIC"
            );
            log.info("Verified table equipment_inspections");
        } catch (Exception ex) {
            log.warn("Could not create equipment_inspections: {}", ex.getMessage());
        }
    }

    private void createClearanceAssessmentTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS clearance_assessment_notices ("
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "assessment_office TEXT, "
                            + "assessment_notice_ref TEXT, "
                            + "assessment_model TEXT, "
                            + "assessment_customs_reference TEXT, "
                            + "assessment_declarant_reference TEXT, "
                            + "assessment_reference TEXT, "
                            + "assessment_packages TEXT, "
                            + "assessment_declarant_id TEXT, "
                            + "assessment_declarant_name TEXT, "
                            + "assessment_declarant_address TEXT, "
                            + "assessment_declarant_cha_exp TEXT, "
                            + "assessment_consignee_id TEXT, "
                            + "assessment_consignee_name TEXT, "
                            + "assessment_consignee_address TEXT, "
                            + "assessment_tax_otc TEXT, "
                            + "assessment_tax_com TEXT, "
                            + "assessment_tax_exm TEXT, "
                            + "assessment_tax_cid TEXT, "
                            + "assessment_tax_sur TEXT, "
                            + "assessment_tax_xid TEXT, "
                            + "assessment_tax_vat TEXT, "
                            + "assessment_tax_vel TEXT, "
                            + "assessment_total_assessed TEXT, "
                            + "assessment_total_paid TEXT, "
                            + "page3_original_name TEXT, "
                            + "page3_stored_name TEXT, "
                            + "page3_content_type TEXT, "
                            + "ocr_text_page3 TEXT, "
                            + "PRIMARY KEY (chassis_no)"
                            + ")"
            );
            log.info("Verified table clearance_assessment_notices");
        } catch (Exception ex) {
            log.warn("Could not create clearance_assessment_notices: {}", ex.getMessage());
        }
    }

    private void createClearanceWorkingSheetsTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS clearance_working_sheets ("
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "worksheet_ref TEXT, "
                            + "worksheet_hs_code TEXT, "
                            + "worksheet_vehicle_type TEXT, "
                            + "worksheet_reference_no TEXT, "
                            + "worksheet_vessel_name TEXT, "
                            + "worksheet_chassis_no TEXT, "
                            + "worksheet_agents_fob TEXT, "
                            + "worksheet_agents_fob_calc TEXT, "
                            + "worksheet_invoiced_fob TEXT, "
                            + "worksheet_agents_freight TEXT, "
                            + "worksheet_invoiced_freight TEXT, "
                            + "worksheet_agents_insurance TEXT, "
                            + "worksheet_invoiced_insurance TEXT, "
                            + "worksheet_options_value TEXT, "
                            + "worksheet_bl_freight_calc TEXT, "
                            + "worksheet_bl_freight_amount TEXT, "
                            + "worksheet_bl_date TEXT, "
                            + "worksheet_manufacture_date TEXT, "
                            + "worksheet_age_difference TEXT, "
                            + "worksheet_first_registration_date TEXT, "
                            + "worksheet_website_value TEXT, "
                            + "worksheet_local_taxes TEXT, "
                            + "worksheet_fifteen_percent TEXT, "
                            + "worksheet_fob_value85 TEXT, "
                            + "worksheet_fob_value85_currency TEXT, "
                            + "worksheet_lc_no TEXT, "
                            + "worksheet_lc_amount TEXT, "
                            + "worksheet_lc_bank TEXT, "
                            + "worksheet_lc_importer TEXT, "
                            + "worksheet_lc_issue_date TEXT, "
                            + "worksheet_lc_expiry_date TEXT, "
                            + "worksheet_lc_amendment_date TEXT, "
                            + "worksheet_clearing_agent TEXT, "
                            + "worksheet_cha_no TEXT, "
                            + "worksheet_fiscal_fob TEXT, "
                            + "worksheet_fiscal_freight TEXT, "
                            + "worksheet_fiscal_insurance TEXT, "
                            + "worksheet_fiscal_options TEXT, "
                            + "worksheet_fiscal_total TEXT, "
                            + "worksheet_fiscal_total_currency TEXT, "
                            + "worksheet_checked_by TEXT, "
                            + "worksheet_appraiser_name TEXT, "
                            + "page4_original_name TEXT, "
                            + "page4_stored_name TEXT, "
                            + "page4_content_type TEXT, "
                            + "ocr_text_page4 TEXT, "
                            + "PRIMARY KEY (chassis_no)"
                            + ")"
            );
            log.info("Verified table clearance_working_sheets");
            tryExecute("ALTER TABLE clearance_working_sheets ADD COLUMN worksheet_agents_fob_calc TEXT NULL");
            tryExecute("ALTER TABLE clearance_working_sheets ADD COLUMN worksheet_fob_value85_currency TEXT NULL");
            alignWorksheetFobValue85CurrencyColumn();
            tryExecute("ALTER TABLE clearance_working_sheets ADD COLUMN worksheet_cha_no TEXT NULL");
            tryExecute("ALTER TABLE clearance_working_sheets ADD COLUMN worksheet_fiscal_total_currency TEXT NULL");
            tryExecute("ALTER TABLE clearance_working_sheets ADD COLUMN worksheet_checked_by TEXT NULL");
            tryExecute("ALTER TABLE clearance_working_sheets ADD COLUMN worksheet_appraiser_name TEXT NULL");
        } catch (Exception ex) {
            log.warn("Could not create clearance_working_sheets: {}", ex.getMessage());
        }
    }

    /**
     * Spring's physical naming strategy turns worksheetFobValue85Currency into
     * worksheet_fob_value85currency (no underscore after the digits). The column
     * this app creates is worksheet_fob_value85_currency. Copy any value stored
     * under the old name before Hibernate reads the real column.
     */
    private void alignWorksheetFobValue85CurrencyColumn() {
        boolean legacy = hasTableColumn("clearance_working_sheets", "worksheet_fob_value85currency");
        boolean current = hasTableColumn("clearance_working_sheets", "worksheet_fob_value85_currency");
        if (legacy && !current) {
            try {
                jdbcTemplate.execute(
                        "ALTER TABLE clearance_working_sheets "
                                + "CHANGE COLUMN worksheet_fob_value85currency "
                                + "worksheet_fob_value85_currency TEXT NULL"
                );
                log.info("Renamed clearance_working_sheets.worksheet_fob_value85currency");
            } catch (Exception ex) {
                log.warn("Could not rename worksheet_fob_value85currency: {}", ex.getMessage());
            }
            return;
        }
        if (!legacy || !current) {
            return;
        }
        try {
            jdbcTemplate.update(
                    "UPDATE clearance_working_sheets "
                            + "SET worksheet_fob_value85_currency = worksheet_fob_value85currency "
                            + "WHERE (worksheet_fob_value85_currency IS NULL "
                            + "OR TRIM(worksheet_fob_value85_currency) = '') "
                            + "AND worksheet_fob_value85currency IS NOT NULL "
                            + "AND TRIM(worksheet_fob_value85currency) <> ''"
            );
        } catch (Exception ex) {
            log.warn("Could not copy worksheet_fob_value85currency: {}", ex.getMessage());
        }
    }

    private void createClearanceBillsOfLadingTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS clearance_bills_of_lading ("
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "bl_no TEXT, "
                            + "date_of_bl_issue TEXT, "
                            + "landing_cost_usd TEXT, "
                            + "bl_exchange_rate TEXT, "
                            + "landing_cost_lkr TEXT, "
                            + "page5_original_name TEXT, "
                            + "page5_stored_name TEXT, "
                            + "page5_content_type TEXT, "
                            + "ocr_text_page5 TEXT, "
                            + "PRIMARY KEY (chassis_no)"
                            + ") ENGINE=InnoDB ROW_FORMAT=DYNAMIC"
            );
            log.info("Verified table clearance_bills_of_lading");
        } catch (Exception ex) {
            log.warn("Could not create clearance_bills_of_lading: {}", ex.getMessage());
        }
    }

    private void createClearanceChargeAdvicesTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS clearance_charge_advices ("
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "charge_advice_reference_no TEXT, "
                            + "charge_advice_issue_date TEXT, "
                            + "charge_advice_customer_name TEXT, "
                            + "charge_advice_generated_by TEXT, "
                            + "charge_advice_vessel_name TEXT, "
                            + "charge_advice_in_bound_voyage TEXT, "
                            + "charge_advice_out_bound_voyage TEXT, "
                            + "charge_advice_chassis_no TEXT, "
                            + "charge_advice_vessel_name_voyage TEXT, "
                            + "charge_advice_date_of_discharge TEXT, "
                            + "charge_advice_date_of_delivery TEXT, "
                            + "charge_advice_mt_or_cbm TEXT, "
                            + "charge_advice_invoice_details_json TEXT, "
                            + "charge_advice_total_amount_usd TEXT, "
                            + "charge_advice_total_amount_slr TEXT, "
                            + "charge_advice_total_tax_slr TEXT, "
                            + "charge_advice_total_invoice_slr TEXT, "
                            + "charge_advice_conversion_rate TEXT, "
                            + "charge_advice_conversion_date TEXT, "
                            + "page6_original_name TEXT, "
                            + "page6_stored_name TEXT, "
                            + "page6_content_type TEXT, "
                            + "ocr_text_page6 TEXT, "
                            + "PRIMARY KEY (chassis_no)"
                            + ") ENGINE=InnoDB ROW_FORMAT=DYNAMIC"
            );
            log.info("Verified table clearance_charge_advices");
            alignTableCollationWith("clearance_charge_advices", "clearance_documents", "chassis_no");
        } catch (Exception ex) {
            log.warn("Could not create clearance_charge_advices: {}", ex.getMessage());
        }
    }

    private void alignTableCollationWith(String targetTable, String referenceTable, String column) {
        try {
            String refCollation = columnCollation(referenceTable, column);
            String targetCollation = columnCollation(targetTable, column);
            if (refCollation == null || refCollation.equalsIgnoreCase(targetCollation)) {
                return;
            }
            if (!refCollation.matches(RegexConstants.Text.SQL_IDENT)) {
                return;
            }
            String charset = refCollation.contains("_")
                    ? refCollation.substring(0, refCollation.indexOf('_'))
                    : "utf8mb4";
            if (!charset.matches(RegexConstants.Text.SQL_IDENT)) {
                return;
            }
            jdbcTemplate.execute(
                    "ALTER TABLE " + targetTable
                            + " CONVERT TO CHARACTER SET " + charset
                            + " COLLATE " + refCollation
            );
            log.info("Aligned {}.{} collation from {} to {}", targetTable, column, targetCollation, refCollation);
        } catch (Exception ex) {
            log.warn("Could not align collation for {}: {}", targetTable, ex.getMessage());
        }
    }

    private String columnCollation(String table, String column) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT COLLATION_NAME FROM INFORMATION_SCHEMA.COLUMNS "
                            + "WHERE TABLE_SCHEMA = DATABASE() "
                            + "AND UPPER(TABLE_NAME) = UPPER(?) "
                            + "AND UPPER(COLUMN_NAME) = UPPER(?)",
                    String.class,
                    table,
                    column
            );
        } catch (Exception ex) {
            return null;
        }
    }

    private void createClearanceJevicInspectionsTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS clearance_jevic_inspections ("
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "jevic_engine_capacity TEXT, "
                            + "jevic_first_registration TEXT, "
                            + "jevic_engine_no TEXT, "
                            + "jevic_remarks TEXT, "
                            + "PRIMARY KEY (chassis_no)"
                            + ") ENGINE=InnoDB ROW_FORMAT=DYNAMIC"
            );
            copyClearanceColumnIfPresent("jevic_engine_capacity");
            copyClearanceColumnIfPresent("jevic_first_registration");
            copyClearanceColumnIfPresent("jevic_engine_no");
            copyClearanceColumnIfPresent("jevic_remarks");
            log.info("Verified table clearance_jevic_inspections");
        } catch (Exception ex) {
            log.warn("Could not create clearance_jevic_inspections: {}", ex.getMessage());
        }
    }

    private void copyClearanceColumnIfPresent(String column) {
        if (!hasTableColumn("clearance_documents", column)
                || !hasTableColumn("clearance_jevic_inspections", column)) {
            return;
        }
        try {
            jdbcTemplate.update(
                    "INSERT INTO clearance_jevic_inspections (chassis_no, " + column + ") "
                            + "SELECT chassis_no, " + column + " FROM clearance_documents "
                            + "WHERE " + column + " IS NOT NULL AND TRIM(" + column + ") <> '' "
                            + "ON DUPLICATE KEY UPDATE " + column + " = COALESCE("
                            + "NULLIF(TRIM(clearance_jevic_inspections." + column + "), ''), "
                            + "VALUES(" + column + "))"
            );
        } catch (Exception ex) {
            log.warn("Could not copy clearance_documents.{}: {}", column, ex.getMessage());
        }
    }

    private boolean isBitColumn(String table, String column) {
        try {
            String columnType = jdbcTemplate.queryForObject(
                    "SELECT COLUMN_TYPE FROM INFORMATION_SCHEMA.COLUMNS "
                            + "WHERE TABLE_SCHEMA = DATABASE() "
                            + "AND UPPER(TABLE_NAME) = UPPER(?) AND UPPER(COLUMN_NAME) = UPPER(?)",
                    String.class,
                    table,
                    column
            );
            return columnType != null && columnType.toLowerCase().startsWith("bit");
        } catch (Exception ex) {
            return false;
        }
    }

    private void keepCommonVehicleDetailsOnVehicle() {
        copyFact("pre_shipment_inspections", "make", "make", 80);
        copyFact("pre_shipment_inspections", "model", "model", 80);
        copyFact("pre_shipment_inspections", "engine_capacity", "engine_size", 40);
        copyFact("pre_shipment_inspections", "fuel_type", "fuel", 40);
        copyFact("pre_shipment_inspections", "body_colour", "color", 40);
        copyFact("pre_shipment_inspections", "first_registration", "model_year", 40);
        copyFact("clearance_documents", "jevic_make", "make", 80);
        copyFact("clearance_documents", "jevic_model", "model", 80);
        copyFact("clearance_jevic_inspections", "jevic_engine_capacity", "engine_size", 40);
        copyFact("clearance_jevic_inspections", "jevic_first_registration", "model_year", 40);
        copyFact("inspection_certificates", "make", "make", 80);
        copyFact("inspection_certificates", "model", "model", 80);
        copyFact("inspection_certificates", "engine_capacity", "engine_size", 40);
        copyFact("inspection_certificates", "first_registration", "model_year", 40);
        copyFact("standards_certificates", "make", "make", 80);
        copyFact("standards_certificates", "model", "model", 80);
        copyFact("export_certificates", "make", "make", 80);
        copyFact("export_certificates", "model", "model", 80);
        copyFact("export_certificates", "engine_capacity", "engine_size", 40);
        copyFact("export_certificates", "fuel_type", "fuel", 40);
        copyFact("export_certificates", "first_reg_date", "model_year", 40);
        copyFact("export_certificates", "seating_capacity", "seats", 20);
        copyFact("export_certificates", "length_cm", "length_cm", 10);
        copyFact("export_certificates", "width_cm", "width_cm", 10);
        copyFact("export_certificates", "height_cm", "height_cm", 10);
        copyFact("grade_searches", "grade", "grade", 80);

        dropFact("pre_shipment_inspections", "make");
        dropFact("pre_shipment_inspections", "model");
        dropFact("pre_shipment_inspections", "engine_capacity");
        dropFact("pre_shipment_inspections", "fuel_type");
        dropFact("pre_shipment_inspections", "body_colour");
        dropFact("pre_shipment_inspections", "first_registration");
        dropFact("inspection_certificates", "make");
        dropFact("inspection_certificates", "model");
        dropFact("inspection_certificates", "engine_capacity");
        dropFact("inspection_certificates", "first_registration");
        dropFact("standards_certificates", "make");
        dropFact("standards_certificates", "model");
        dropFact("export_certificates", "make");
        dropFact("export_certificates", "model");
        dropFact("export_certificates", "engine_capacity");
        dropFact("export_certificates", "fuel_type");
        dropFact("export_certificates", "first_reg_date");
        dropFact("export_certificates", "seating_capacity");
        dropFact("export_certificates", "length_cm");
        dropFact("export_certificates", "width_cm");
        dropFact("export_certificates", "height_cm");
        dropFact("grade_searches", "grade");
    }

    private void copyFact(String table, String column, String vehicleColumn, int maxLength) {
        if (!hasTableColumn(table, column) || !hasTableColumn("vehicles", vehicleColumn)) {
            return;
        }
        try {
            jdbcTemplate.update(
                    "UPDATE vehicles v JOIN " + table + " s ON s.chassis_no = v.chassis_no "
                            + "SET v." + vehicleColumn + " = LEFT(TRIM(s." + column + "), " + maxLength + ") "
                            + "WHERE s." + column + " IS NOT NULL AND TRIM(s." + column + ") <> ''"
            );
        } catch (Exception ex) {
            log.warn("Could not copy {}.{} onto vehicles.{}: {}", table, column, vehicleColumn, ex.getMessage());
        }
    }

    private void dropFact(String table, String column) {
        if (!hasTableColumn(table, column)) {
            return;
        }
        try {
            jdbcTemplate.execute("ALTER TABLE " + table + " DROP COLUMN " + column);
            log.info("Removed duplicate column {}.{}", table, column);
        } catch (Exception ex) {
            log.warn("Could not drop {}.{}: {}", table, column, ex.getMessage());
        }
    }

    private boolean hasTableColumn(String table, String column) {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS "
                            + "WHERE TABLE_SCHEMA = DATABASE() "
                            + "AND UPPER(TABLE_NAME) = UPPER(?) AND UPPER(COLUMN_NAME) = UPPER(?)",
                    Integer.class,
                    table,
                    column
            );
            return count != null && count > 0;
        } catch (Exception ex) {
            return false;
        }
    }

    private void createAppSettingsTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS app_settings ("
                            + "setting_key VARCHAR(40) NOT NULL, "
                            + "setting_value VARCHAR(120) NOT NULL, "
                            + "PRIMARY KEY (setting_key)"
                            + ")"
            );
            jdbcTemplate.execute(
                    "ALTER TABLE app_settings MODIFY COLUMN setting_value VARCHAR(120) NOT NULL"
            );
            log.info("Verified table app_settings");
        } catch (Exception ex) {
            log.warn("Could not create app_settings: {}", ex.getMessage());
        }
    }

    private void createVehicleExtraCostsTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS vehicle_extra_costs ("
                            + "id BIGINT NOT NULL AUTO_INCREMENT, "
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "cost_date VARCHAR(10) NOT NULL, "
                            + "reason VARCHAR(200) NOT NULL, "
                            + "amount VARCHAR(40) NOT NULL, "
                            + "PRIMARY KEY (id), "
                            + "KEY idx_vehicle_extra_costs_chassis (chassis_no)"
                            + ")"
            );
            log.info("Verified table vehicle_extra_costs");
        } catch (Exception ex) {
            log.warn("Could not create vehicle_extra_costs: {}", ex.getMessage());
        }
    }

    private void createVehicleShareLinksTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS vehicle_share_links ("
                            + "id BIGINT NOT NULL AUTO_INCREMENT, "
                            + "public_token VARCHAR(36) NOT NULL, "
                            + "chassis_no VARCHAR(40) NOT NULL, "
                            + "active BIT NOT NULL, "
                            + "created_at DATETIME NOT NULL, "
                            + "PRIMARY KEY (id), "
                            + "UNIQUE KEY uk_vehicle_share_token (public_token), "
                            + "KEY idx_vehicle_share_chassis (chassis_no)"
                            + ")"
            );
            log.info("Verified table vehicle_share_links");
        } catch (Exception ex) {
            log.warn("Could not create vehicle_share_links: {}", ex.getMessage());
        }
    }

    private void createPipelineFlowsTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS pipeline_flows ("
                            + "id BIGINT NOT NULL AUTO_INCREMENT, "
                            + "flow_key VARCHAR(40) NOT NULL, "
                            + "title VARCHAR(80) NOT NULL, "
                            + "description VARCHAR(160), "
                            + "icon VARCHAR(40), "
                            + "sort_order INT NOT NULL, "
                            + "PRIMARY KEY (id), "
                            + "UNIQUE KEY uk_pipeline_flows_key (flow_key)"
                            + ")"
            );
            log.info("Verified table pipeline_flows");
        } catch (Exception ex) {
            log.warn("Could not create pipeline_flows: {}", ex.getMessage());
        }
    }

    private void seedPipelineFlows() {
        for (FlowPipeline flow : FlowPipeline.values()) {
            try {
                Integer count = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM pipeline_flows WHERE flow_key = ?",
                        Integer.class,
                        flow.getFlowKey()
                );
                if (count > 0) {
                    continue;
                }
                jdbcTemplate.update(
                        "INSERT INTO pipeline_flows (flow_key, title, description, icon, sort_order) VALUES (?, ?, ?, ?, ?)",
                        flow.getFlowKey(),
                        flow.getTitle(),
                        flow.getDescription(),
                        flow.getIcon(),
                        flow.getSortOrder()
                );
                log.info("Seeded pipeline_flows row {}", flow.getFlowKey());
            } catch (Exception ex) {
                log.warn("Could not seed pipeline_flows {}: {}", flow.getFlowKey(), ex.getMessage());
            }
        }
    }

    private void createPipelineStagesTable() {
        try {
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS pipeline_stages ("
                            + "id BIGINT NOT NULL AUTO_INCREMENT, "
                            + "flow_id BIGINT NOT NULL, "
                            + "stage_key VARCHAR(40) NOT NULL, "
                            + "title VARCHAR(80) NOT NULL, "
                            + "subtitle VARCHAR(120), "
                            + "sort_order INT NOT NULL, "
                            + "enabled TINYINT(1) NOT NULL DEFAULT 1, "
                            + "PRIMARY KEY (id), "
                            + "UNIQUE KEY uk_pipeline_stages_flow_id_stage (flow_id, stage_key), "
                            + "CONSTRAINT fk_pipeline_stages_flow FOREIGN KEY (flow_id) REFERENCES pipeline_flows (id)"
                            + ")"
            );
            log.info("Verified table pipeline_stages");
        } catch (Exception ex) {
            log.warn("Could not create pipeline_stages: {}", ex.getMessage());
        }
    }

    private void migratePipelineStagesToFlowId() {
        if (hasColumn("flow_key")) {
            return;
        }
        try {
            if (hasColumn("flow_id")) {
                jdbcTemplate.execute("ALTER TABLE pipeline_stages ADD COLUMN flow_id BIGINT NULL");
            }
            jdbcTemplate.update(
                    "UPDATE pipeline_stages s INNER JOIN pipeline_flows f ON f.flow_key = s.flow_key "
                            + "SET s.flow_id = f.id WHERE s.flow_id IS NULL"
            );
            tryExecute("ALTER TABLE pipeline_stages DROP INDEX uk_pipeline_stages_flow_stage");
            tryExecute("ALTER TABLE pipeline_stages DROP COLUMN flow_key");
            tryExecute("ALTER TABLE pipeline_stages MODIFY COLUMN flow_id BIGINT NOT NULL");
            tryExecute("ALTER TABLE pipeline_stages ADD UNIQUE KEY uk_pipeline_stages_flow_id_stage (flow_id, stage_key)");
            ensurePipelineStagesFlowForeignKey();
            log.info("Migrated pipeline_stages.flow_key to flow_id");
        } catch (Exception ex) {
            log.warn("Could not migrate pipeline_stages to flow_id: {}", ex.getMessage());
        }
    }

    private void addPipelineStageEnabledColumn() {
        try {
            if (!hasTableColumn("pipeline_stages", "enabled")) {
                jdbcTemplate.execute(
                        "ALTER TABLE pipeline_stages ADD COLUMN enabled TINYINT(1) NOT NULL DEFAULT 1"
                );
                log.info("Added pipeline_stages.enabled");
                return;
            }
            if (isBitColumn("pipeline_stages", "enabled")) {
                jdbcTemplate.update("UPDATE pipeline_stages SET enabled = 1");
                jdbcTemplate.execute(
                        "ALTER TABLE pipeline_stages MODIFY COLUMN enabled TINYINT(1) NOT NULL DEFAULT 1"
                );
                log.info("Converted pipeline_stages.enabled from BIT to TINYINT default 1");
            }
        } catch (Exception ex) {
            log.warn("Could not add pipeline_stages.enabled: {}", ex.getMessage());
        }
    }

    private void ensurePipelineStagesFlowForeignKey() {
        tryExecute(
                "ALTER TABLE pipeline_stages ADD CONSTRAINT fk_pipeline_stages_flow "
                        + "FOREIGN KEY (flow_id) REFERENCES pipeline_flows (id)"
        );
    }

    private boolean hasColumn(String column) {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS "
                            + "WHERE TABLE_SCHEMA = DATABASE() "
                            + "AND UPPER(TABLE_NAME) = UPPER(?) AND UPPER(COLUMN_NAME) = UPPER(?)",
                    Integer.class,
                    "pipeline_stages",
                    column
            );
            return count <= 0;
        } catch (Exception ex) {
            return true;
        }
    }

    private void tryExecute(String sql) {
        try {
            jdbcTemplate.execute(sql);
        } catch (Exception ex) {
            log.debug("Skipped SQL [{}]: {}", sql, ex.getMessage());
        }
    }

    private void widenColumn() {
        try {
            jdbcTemplate.execute(
                    "ALTER TABLE " + "vehicles" + " MODIFY COLUMN " + "model_year" + " " + "VARCHAR(40)"
            );
            log.info("Verified column {}.{} as {}", "vehicles", "model_year", "VARCHAR(40)");
        } catch (Exception ex) {
            log.warn("Could not alter {}.{} to {}: {}", "vehicles", "model_year", "VARCHAR(40)", ex.getMessage());
        }
        widenClearanceDocumentVarcharColumns();
    }

    /**
     * OCR and form paste can exceed the original VARCHAR(20–80) widths.
     * TEXT is stored off-page, so this also avoids the InnoDB row-size limit.
     */
    private void widenClearanceDocumentVarcharColumns() {
        try {
            List<String> columns = jdbcTemplate.queryForList(
                    "SELECT COLUMN_NAME FROM information_schema.COLUMNS "
                            + "WHERE TABLE_SCHEMA = DATABASE() "
                            + "AND TABLE_NAME = 'clearance_documents' "
                            + "AND DATA_TYPE = 'varchar' "
                            + "AND COLUMN_NAME <> 'chassis_no'",
                    String.class
            );
            for (String column : columns) {
                if (column == null || !column.matches(RegexConstants.Text.SQL_IDENT)) {
                    continue;
                }
                jdbcTemplate.execute(
                        "ALTER TABLE clearance_documents MODIFY COLUMN `" + column + "` TEXT"
                );
                log.info("Verified column clearance_documents.{} as TEXT", column);
            }
        } catch (Exception ex) {
            log.warn("Could not widen clearance_documents varchar columns: {}", ex.getMessage());
        }
    }
}
