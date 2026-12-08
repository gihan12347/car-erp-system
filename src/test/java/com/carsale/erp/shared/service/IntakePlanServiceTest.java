package com.carsale.erp.shared.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.carsale.erp.shared.pipeline.FlowPipeline;
import com.carsale.erp.shared.pipeline.FlowStage;
import com.carsale.erp.shared.utils.PipelineStageUtils;
import com.carsale.erp.shared.vehicle.Vehicle;

class IntakePlanServiceTest {

    @Test
    void leavingAPipelineOutSkipsItsStages() {
        assertTrue(IntakePlanService.keysToSkip(false, true, true).containsAll(PipelineStageUtils.IMPORT_STAGE_KEYS));
        assertFalse(IntakePlanService.keysToSkip(false, true, true).contains(FlowStage.BILL_OF_LADING.getStageKey()));
        assertFalse(IntakePlanService.keysToSkip(false, true, true).contains(FlowStage.INSPECTION.getStageKey()));

        assertTrue(IntakePlanService.keysToSkip(true, false, true).contains(FlowStage.DECLARATION.getStageKey()));
        assertFalse(IntakePlanService.keysToSkip(true, false, true).contains(FlowStage.WORKSHEET.getStageKey()));
        assertFalse(IntakePlanService.keysToSkip(true, false, true).contains(FlowStage.AUCTION.getStageKey()));

        assertTrue(IntakePlanService.keysToSkip(true, true, false).containsAll(PipelineStageUtils.PREP_STAGE_KEYS));
        assertTrue(IntakePlanService.keysToSkip(false, false, false).contains(FlowStage.YARD.getStageKey()));
        assertTrue(IntakePlanService.keysToSkip(false, false, false).contains(FlowStage.ASSESSMENT.getStageKey()));
    }

    @Test
    void leavingASectionOutSkipsOnlyThatStep() {
        Set<String> selected = new LinkedHashSet<String>();
        selected.add(FlowStage.AUCTION.getStageKey());
        selected.add(FlowStage.PHOTOS.getStageKey());
        selected.add(FlowStage.BILL_OF_LADING.getStageKey());
        selected.add(FlowStage.INSPECTION.getStageKey());

        Set<String> skipped = IntakePlanService.keysToSkip(true, true, true, selected);
        assertTrue(skipped.contains(FlowStage.PRESHIP.getStageKey()));
        assertTrue(skipped.contains(FlowStage.WORKSHEET.getStageKey()));
        assertTrue(skipped.contains(FlowStage.DECLARATION.getStageKey()));
        assertTrue(skipped.contains(FlowStage.WORKSHOP.getStageKey()));
        assertFalse(skipped.contains(FlowStage.AUCTION.getStageKey()));
        assertFalse(skipped.contains(FlowStage.PHOTOS.getStageKey()));
        assertFalse(skipped.contains(FlowStage.BILL_OF_LADING.getStageKey()));
        assertFalse(skipped.contains(FlowStage.INSPECTION.getStageKey()));

        assertTrue(IntakePlanService.keysToSkip(false, true, true, selected).contains(FlowStage.AUCTION.getStageKey()));
    }

    @Test
    void redirectOpensTheNextSelectedStep() {
        PipelineStageUtils.setSkippedStagesLookup(chassis -> {
            Set<String> skipped = new LinkedHashSet<String>();
            skipped.add(FlowStage.PRESHIP.getStageKey());
            skipped.add(FlowStage.EQUIPMENT.getStageKey());
            return skipped;
        });
        try {
            String next = PipelineStageUtils.redirectAfterStageSave(
                    "ABC1",
                    FlowPipeline.IMPORT.getCurrentBase(),
                    PipelineStageUtils.IMPORT_STAGE_KEYS,
                    FlowStage.AUCTION.getStageKey());
            assertEquals("/import/ABC1?stage=jevic", next);
        } finally {
            PipelineStageUtils.setSkippedStagesLookup(null);
        }
    }

    @Test
    void redirectLeavesThePipelineWhenLaterSectionsWereLeftOut() {
        PipelineStageUtils.setSkippedStagesLookup(chassis -> {
            Set<String> skipped = new LinkedHashSet<String>(PipelineStageUtils.IMPORT_STAGE_KEYS);
            skipped.remove(FlowStage.AUCTION.getStageKey());
            return skipped;
        });
        try {
            String next = PipelineStageUtils.redirectAfterStageSave(
                    "ABC1",
                    FlowPipeline.IMPORT.getCurrentBase(),
                    PipelineStageUtils.IMPORT_STAGE_KEYS,
                    FlowStage.AUCTION.getStageKey());
            assertEquals("/customs/ABC1", next);
        } finally {
            PipelineStageUtils.setSkippedStagesLookup(null);
        }
    }

    @Test
    void basicsStageAppearsOnlyWhenImportWasLeftOut() {
        assertEquals("-", IntakePlanService.encode(false, false, false));
        assertEquals("customs,prep", IntakePlanService.encode(false, true, true));

        Vehicle legacy = new Vehicle();
        assertFalse(IntakePlanService.usesBasics(legacy));

        Vehicle skippedImport = new Vehicle();
        skippedImport.setSelectedPipelines("customs");
        assertTrue(IntakePlanService.usesBasics(skippedImport));

        Vehicle withImport = new Vehicle();
        withImport.setSelectedPipelines("import,prep");
        assertFalse(IntakePlanService.usesBasics(withImport));
    }

    @Test
    void unselectedCustomsSkipsTheCustomsPipeline() {
        assertEquals(FlowPipeline.CUSTOMS, PipelineStageUtils.nextSelectedPipeline(FlowPipeline.IMPORT, null));
        assertEquals(FlowPipeline.PREP, PipelineStageUtils.nextSelectedPipeline(FlowPipeline.CUSTOMS, null));

        assertEquals(FlowPipeline.CUSTOMS, PipelineStageUtils.nextSelectedPipeline(FlowPipeline.IMPORT, "import,customs,prep"));
        assertEquals(FlowPipeline.PREP, PipelineStageUtils.nextSelectedPipeline(FlowPipeline.CUSTOMS, "customs,prep"));

        assertEquals(FlowPipeline.PREP, PipelineStageUtils.nextSelectedPipeline(FlowPipeline.IMPORT, "import,prep"));
        assertEquals(FlowPipeline.PREP, PipelineStageUtils.nextSelectedPipeline(FlowPipeline.CUSTOMS, "import,prep"));
        assertNull(PipelineStageUtils.nextSelectedPipeline(FlowPipeline.CUSTOMS, "import,customs"));
        assertNull(PipelineStageUtils.nextSelectedPipeline(FlowPipeline.IMPORT, "import"));
        assertNull(PipelineStageUtils.nextSelectedPipeline(FlowPipeline.IMPORT, "-"));
    }
}
