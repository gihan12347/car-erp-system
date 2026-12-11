package com.carsale.erp.shared.dto;

import com.carsale.erp.shared.pipeline.FlowStage;
import com.carsale.erp.shared.repository.PipelineProgress;
import com.carsale.erp.shared.utils.PipelineStageUtils;
import lombok.Getter;

import java.util.Collections;
import java.util.List;
import java.util.Set;

@Getter
public class CustomsProgress implements PipelineProgress {
    private final boolean blReady;
    private final boolean declarationReady;
    private final boolean assessmentReady;
    private final boolean chargeAdviceReady;
    private final boolean worksheetReady;
    private final Set<String> skippedStages;

    public CustomsProgress(boolean blReady, boolean declarationReady, boolean assessmentReady, boolean worksheetReady) {
        this(blReady, declarationReady, assessmentReady, false, worksheetReady, Collections.emptySet());
    }

    public CustomsProgress(
            boolean blReady,
            boolean declarationReady,
            boolean assessmentReady,
            boolean worksheetReady,
            Set<String> skippedStages
    ) {
        this(blReady, declarationReady, assessmentReady, false, worksheetReady, skippedStages);
    }

    public CustomsProgress(
            boolean blReady,
            boolean declarationReady,
            boolean assessmentReady,
            boolean chargeAdviceReady,
            boolean worksheetReady,
            Set<String> skippedStages
    ) {
        this.blReady = blReady;
        this.declarationReady = declarationReady;
        this.assessmentReady = assessmentReady;
        this.chargeAdviceReady = chargeAdviceReady;
        this.worksheetReady = worksheetReady;
        this.skippedStages = skippedStages == null ? Collections.emptySet() : skippedStages;
    }

    @Override
    public boolean hasAnyCompletedStage() {
        return completedCount() > 0;
    }

    public int completedCount() {
        return PipelineStageUtils.completedCount(PipelineStageUtils.CUSTOMS_STAGE_KEYS, this);
    }

    public boolean isStageFilled(String stageKey) {
        if (FlowStage.BILL_OF_LADING.getStageKey().equals(stageKey)) {
            return blReady;
        }
        if (FlowStage.ASSESSMENT.getStageKey().equals(stageKey)) {
            return assessmentReady;
        }
        if (FlowStage.CHARGE_ADVICE.getStageKey().equals(stageKey)) {
            return chargeAdviceReady;
        }
        if (FlowStage.WORKSHEET.getStageKey().equals(stageKey)) {
            return worksheetReady;
        }
        return FlowStage.DECLARATION.getStageKey().equals(stageKey) && declarationReady;
    }

    public boolean isStageSkipped(String stageKey) {
        return stageKey != null && skippedStages.contains(stageKey) && !isStageFilled(stageKey);
    }

    public boolean isStageComplete(String stageKey) {
        return isStageFilled(stageKey) || (stageKey != null && skippedStages.contains(stageKey));
    }

    @Override
    public boolean isPipelineCompleted() {
        return PipelineStageUtils.isPipelineCompleted(PipelineStageUtils.CUSTOMS_STAGE_KEYS, this);
    }

    public String firstIncompleteStageKey(List<String> keys) {
        if (keys == null) {
            return null;
        }
        for (String key : keys) {
            if (PipelineStageUtils.isIncomplete(key, this)) {
                return key;
            }
        }
        return null;
    }
}
