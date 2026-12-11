package com.carsale.erp.customspipeline;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import java.util.Collections;
import com.carsale.erp.shared.dto.CustomsProgress;

class CustomsProgressServiceTest {

    @Test
    void clearanceIsCompleteWhenBlDeclarationAssessmentAndChargeAdviceAreDone() {
        CustomsProgress pending = new CustomsProgress(false, false, false, false, false, Collections.emptySet());
        CustomsProgress blOnly = new CustomsProgress(true, false, false, false, false, Collections.emptySet());
        CustomsProgress twoOfFour = new CustomsProgress(true, true, false, false, false, Collections.emptySet());
        CustomsProgress threeOfFour = new CustomsProgress(true, true, true, false, false, Collections.emptySet());
        CustomsProgress complete = new CustomsProgress(true, true, true, true, false, Collections.emptySet());

        assertThat(pending.completedCount()).isEqualTo(0);
        assertThat(pending.isPipelineCompleted()).isFalse();
        assertThat(blOnly.completedCount()).isEqualTo(1);
        assertThat(blOnly.isPipelineCompleted()).isFalse();
        assertThat(twoOfFour.completedCount()).isEqualTo(2);
        assertThat(twoOfFour.isPipelineCompleted()).isFalse();
        assertThat(threeOfFour.completedCount()).isEqualTo(3);
        assertThat(threeOfFour.isPipelineCompleted()).isFalse();
        assertThat(complete.completedCount()).isEqualTo(4);
        assertThat(complete.isPipelineCompleted()).isTrue();
        assertThat(pending.firstIncompleteStageKey(java.util.Arrays.asList("bl", "declaration", "assessment", "charge-advice")))
                .isEqualTo("bl");
        assertThat(threeOfFour.firstIncompleteStageKey(java.util.Arrays.asList("bl", "declaration", "assessment", "charge-advice")))
                .isEqualTo("charge-advice");
        assertThat(complete.firstIncompleteStageKey(java.util.Arrays.asList("bl", "declaration", "assessment", "charge-advice")))
                .isNull();
    }

    @Test
    void skippedCustomsStageCountsAsComplete() {
        CustomsProgress skippedBl = new CustomsProgress(
                false, false, false, false, Collections.singleton("bl"));

        assertThat(skippedBl.isStageSkipped("bl")).isTrue();
        assertThat(skippedBl.isStageComplete("bl")).isTrue();
        assertThat(skippedBl.completedCount()).isEqualTo(1);
        assertThat(skippedBl.isPipelineCompleted()).isFalse();
        assertThat(skippedBl.firstIncompleteStageKey(java.util.Arrays.asList("bl", "declaration", "assessment")))
                .isEqualTo("declaration");
    }
}
