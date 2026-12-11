package com.carsale.erp.customspipeline.document;

import com.carsale.erp.importpipeline.util.AuctionParseResult;
import com.carsale.erp.shared.document.document.ChargeAdvice;
import com.carsale.erp.shared.dto.SaleProgress;
import com.carsale.erp.shared.ocr.DocumentAiClient;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChargeAdviceParseTest {

    @Test
    void parsesAllChargeAdviceDocumentAiEntitiesIncludingMultipleInvoiceLines() {
        ChargeAdvice parser = new ChargeAdvice("b46d8f439a1472a6");
        List<SaleProgress.DocumentAiEntity> entities = Arrays.asList(
                new SaleProgress.DocumentAiEntity("reference_no", "INV250517275", 0.99),
                new SaleProgress.DocumentAiEntity("issue_date", "2025-05-17", 0.99),
                new SaleProgress.DocumentAiEntity("customer_name", "COLOMBO MOTOR TRADING COMPANY", 0.99),
                new SaleProgress.DocumentAiEntity("generated_by", "Buddhika", 0.99),
                new SaleProgress.DocumentAiEntity("vessel_name", "7JZJ-ORION LEADER", 0.99),
                new SaleProgress.DocumentAiEntity("in_bound_voyage", "054 03:05:2025", 0.99),
                new SaleProgress.DocumentAiEntity("out_bound_voyage", "054 12:05:2025", 0.99),
                new SaleProgress.DocumentAiEntity("chassis_details", "RV5-1249982 7JZJ/054 2025-05-04 2025-05-17 13", 0.99),
                new SaleProgress.DocumentAiEntity("chassis_no", "RV5-1249982", 0.99),
                new SaleProgress.DocumentAiEntity("vessel_name_voyage", "7JZJ/054", 0.99),
                new SaleProgress.DocumentAiEntity("date_of_discharge", "2025-05-04", 0.99),
                new SaleProgress.DocumentAiEntity("date_of_delivery", "2025-05-17", 0.99),
                new SaleProgress.DocumentAiEntity("mt_or_cbm", "13", 0.99),
                new SaleProgress.DocumentAiEntity("invoice_details", "LNDVH ...", 0.99),
                new SaleProgress.DocumentAiEntity("tariff", "LNDVH", 0.99),
                new SaleProgress.DocumentAiEntity("description", "Landing & Delivery and Shipping Charge for Import Motor Vehicle", 0.99),
                new SaleProgress.DocumentAiEntity("qty", "13", 0.99),
                new SaleProgress.DocumentAiEntity("tariff_rate", "1.50", 0.99),
                new SaleProgress.DocumentAiEntity("amount_usd", "19.5000", 0.99),
                new SaleProgress.DocumentAiEntity("invoice_details", "STRIMPVH ...", 0.99),
                new SaleProgress.DocumentAiEntity("tariff", "STRIMPVH", 0.99),
                new SaleProgress.DocumentAiEntity("description", "Storage Charge for Import Vehicle", 0.99),
                new SaleProgress.DocumentAiEntity("qty", "52", 0.99),
                new SaleProgress.DocumentAiEntity("tariff_rate", "0.60", 0.99),
                new SaleProgress.DocumentAiEntity("amount_usd", "31.2000", 0.99),
                new SaleProgress.DocumentAiEntity("total_amount_usd", "50.70(USD)", 0.99),
                new SaleProgress.DocumentAiEntity("total_amount_slr", "15,344.86(SLR)", 0.99),
                new SaleProgress.DocumentAiEntity("total_tax_slr", "3,226.36(SLR)", 0.99),
                new SaleProgress.DocumentAiEntity("total_invoice_slr", "18,572.00(SLR)", 0.99),
                new SaleProgress.DocumentAiEntity("conversion_rate", "302.6600", 0.99),
                new SaleProgress.DocumentAiEntity("conversion_date", "2025-05-17", 0.99)
        );

        AuctionParseResult result = parser.parsePage(new DocumentAiClient.DocumentAiResult("Charge Advice", entities));

        assertThat(result.isSuccess()).isTrue();
        assertThat(parser.getProcessorId()).isEqualTo("b46d8f439a1472a6");
        assertThat(result.getFields().get("chargeAdviceReferenceNo")).isEqualTo("INV250517275");
        assertThat(result.getFields().get("chargeAdviceIssueDate")).isEqualTo("2025-05-17");
        assertThat(result.getFields().get("chargeAdviceCustomerName")).isEqualTo("COLOMBO MOTOR TRADING COMPANY");
        assertThat(result.getFields().get("chargeAdviceGeneratedBy")).isEqualTo("Buddhika");
        assertThat(result.getFields().get("chargeAdviceVesselName")).isEqualTo("7JZJ-ORION LEADER");
        assertThat(result.getFields().get("chargeAdviceInBoundVoyage")).isEqualTo("054 03:05:2025");
        assertThat(result.getFields().get("chargeAdviceOutBoundVoyage")).isEqualTo("054 12:05:2025");
        assertThat(result.getFields().get("chargeAdviceChassisNo")).isEqualTo("RV5-1249982");
        assertThat(result.getFields().get("chargeAdviceVesselNameVoyage")).isEqualTo("7JZJ/054");
        assertThat(result.getFields().get("chargeAdviceDateOfDischarge")).isEqualTo("2025-05-04");
        assertThat(result.getFields().get("chargeAdviceDateOfDelivery")).isEqualTo("2025-05-17");
        assertThat(result.getFields().get("chargeAdviceMtOrCbm")).isEqualTo("13");
        assertThat(result.getFields().get("chargeAdviceTotalAmountUsd")).isEqualTo("50.70");
        assertThat(result.getFields().get("chargeAdviceTotalAmountSlr")).isEqualTo("15,344.86");
        assertThat(result.getFields().get("chargeAdviceTotalTaxSlr")).isEqualTo("3,226.36");
        assertThat(result.getFields().get("chargeAdviceTotalInvoiceSlr")).isEqualTo("18,572.00");
        assertThat(result.getFields().get("chargeAdviceConversionRate")).isEqualTo("302.6600");
        assertThat(result.getFields().get("chargeAdviceConversionDate")).isEqualTo("2025-05-17");
        assertThat(result.getFields().get("chargeAdviceInvoiceDetailsJson"))
                .contains("LNDVH")
                .contains("19.5000")
                .contains("STRIMPVH")
                .contains("31.2000");
    }
}
