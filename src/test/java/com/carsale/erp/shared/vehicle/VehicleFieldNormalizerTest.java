package com.carsale.erp.shared.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class VehicleFieldNormalizerTest {

    @Test
    void litresBecomeCubicCentimetres() {
        assertThat(VehicleFieldNormalizer.displayEngineCc("0.65KW/L")).isEqualTo("650cc");
        assertThat(VehicleFieldNormalizer.displayEngineCc("0.65 kW/L")).isEqualTo("650cc");
        assertThat(VehicleFieldNormalizer.displayEngineCc("1.5 L")).isEqualTo("1500cc");
        assertThat(VehicleFieldNormalizer.displayEngineCc("650")).isEqualTo("650cc");
        assertThat(VehicleFieldNormalizer.displayEngineCc("1,200 cc")).isEqualTo("1200cc");
    }

    @Test
    void yearDropsMonthAndDay() {
        assertThat(VehicleFieldNormalizer.displayYear("2023/02/01")).isEqualTo("2023");
        assertThat(VehicleFieldNormalizer.displayYear("2024-11-11")).isEqualTo("2024");
        assertThat(VehicleFieldNormalizer.displayYear("January 2020")).isEqualTo("2020");
        assertThat(VehicleFieldNormalizer.displayYear("2023")).isEqualTo("2023");
    }
}
