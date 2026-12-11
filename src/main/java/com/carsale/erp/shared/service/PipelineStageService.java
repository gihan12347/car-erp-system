package com.carsale.erp.shared.service;

import lombok.RequiredArgsConstructor;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import com.carsale.erp.shared.model.PipelineFlow;
import com.carsale.erp.shared.model.PipelineStage;
import com.carsale.erp.shared.pipeline.*;
import com.carsale.erp.shared.repository.PipelineFlowRepository;
import com.carsale.erp.shared.repository.PipelineProgress;
import com.carsale.erp.shared.repository.PipelineStageRepository;
import com.carsale.erp.shared.settings.BusinessTypeService;
import com.carsale.erp.shared.utils.PipelineStageUtils;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Order(3)
@RequiredArgsConstructor
public class PipelineStageService implements CommandLineRunner {

    public static final String FLOW_IMPORT = FlowPipeline.IMPORT.getFlowKey();
    public static final String FLOW_CUSTOMS = FlowPipeline.CUSTOMS.getFlowKey();
    public static final String FLOW_PREP = FlowPipeline.PREP.getFlowKey();
    public static final String FLOW_READY = FlowPipeline.READY.getFlowKey();

    private final PipelineFlowRepository pipelineFlowRepository;
    private final PipelineStageRepository pipelineStageRepository;
    private final BusinessTypeService businessTypeService;
    private volatile Map<String, Boolean> enabledByKey = new ConcurrentHashMap<String, Boolean>();


    @Override
    public void run(String... args) {
        ensureDefaults();
        refreshEnabledLookup();
    }

    @Transactional
    public void ensureDefaults() {
        moveJevicToImport();
        moveWorksheetToImport();
        seedIfMissing(FLOW_IMPORT, defaultImport());
        seedIfMissing(FLOW_CUSTOMS, defaultCustoms());
        seedIfMissing(FLOW_PREP, defaultPrep());
        seedIfMissing(FLOW_READY, defaultReady());
        refreshImportDocumentCopy();
        refreshSalePipelineCopy();
        refreshDeclarationCopy();
        removePrepSaleStage();
        placePrepInspectionFirst();
        placeBillOfLadingFirst();
        placeSaleDetailsFirst();
        refreshEnabledLookup();
    }

    @Transactional
    public void moveJevicToImport() {
        PipelineFlow importFlow = pipelineFlowRepository.findByFlowKey(FLOW_IMPORT).orElse(null);
        PipelineFlow customsFlow = pipelineFlowRepository.findByFlowKey(FLOW_CUSTOMS).orElse(null);
        if (importFlow == null || customsFlow == null) {
            return;
        }
        PipelineStage customsJevic = pipelineStageRepository
                .findByFlowIdAndStageKey(customsFlow.getId(), FlowStage.JEVIC.getStageKey())
                .orElse(null);
        if (customsJevic == null) {
            return;
        }
        PipelineStage importJevic = pipelineStageRepository
                .findByFlowIdAndStageKey(importFlow.getId(), FlowStage.JEVIC.getStageKey())
                .orElse(null);
        if (importJevic != null) {
            pipelineStageRepository.delete(customsJevic);
            pipelineStageRepository.flush();
            refreshJevicCopy(importJevic);
            reindex(importFlow.getId());
            reindex(customsFlow.getId());
            return;
        }
        int nextOrder = 0;
        for (PipelineStage existing : pipelineStageRepository.findByFlowIdOrdered(importFlow.getId())) {
            nextOrder = Math.max(nextOrder, existing.getSortOrder() + 1);
        }
        customsJevic.setFlow(importFlow);
        customsJevic.setSortOrder(nextOrder);
        refreshJevicCopy(customsJevic);
        pipelineStageRepository.save(customsJevic);
        reindex(importFlow.getId());
        reindex(customsFlow.getId());
    }

    @Transactional
    public void moveWorksheetToImport() {
        PipelineFlow importFlow = pipelineFlowRepository.findByFlowKey(FLOW_IMPORT).orElse(null);
        PipelineFlow customsFlow = pipelineFlowRepository.findByFlowKey(FLOW_CUSTOMS).orElse(null);
        if (importFlow == null || customsFlow == null) {
            return;
        }
        PipelineStage customsWorksheet = pipelineStageRepository
                .findByFlowIdAndStageKey(customsFlow.getId(), FlowStage.WORKSHEET.getStageKey())
                .orElse(null);
        if (customsWorksheet == null) {
            return;
        }
        PipelineStage importWorksheet = pipelineStageRepository
                .findByFlowIdAndStageKey(importFlow.getId(), FlowStage.WORKSHEET.getStageKey())
                .orElse(null);
        if (importWorksheet != null) {
            pipelineStageRepository.delete(customsWorksheet);
            pipelineStageRepository.flush();
            reindex(importFlow.getId());
            reindex(customsFlow.getId());
            return;
        }
        int nextOrder = 0;
        for (PipelineStage existing : pipelineStageRepository.findByFlowIdOrdered(importFlow.getId())) {
            nextOrder = Math.max(nextOrder, existing.getSortOrder() + 1);
        }
        customsWorksheet.setFlow(importFlow);
        customsWorksheet.setSortOrder(nextOrder);
        pipelineStageRepository.save(customsWorksheet);
        reindex(importFlow.getId());
        reindex(customsFlow.getId());
    }

    @Transactional
    public void refreshSalePipelineCopy() {
        PipelineFlow ready = pipelineFlowRepository.findByFlowKey(FLOW_READY).orElse(null);
        if (ready != null) {
            if (blankOrOneOf(ready.getTitle(), "Ready for sale pipeline")) {
                ready.setTitle(FlowPipeline.READY.getTitle());
            }
            if (blankOrOneOf(ready.getDescription(), "Price and list the vehicle",
                    "Details, listing, and registration")) {
                ready.setDescription(FlowPipeline.READY.getDescription());
            }
            if (blankOrOneOf(ready.getIcon(), "fa-flag-checkered")) {
                ready.setIcon(FlowPipeline.READY.getIcon());
            }
            pipelineFlowRepository.save(ready);
            PipelineStage listing = pipelineStageRepository
                    .findByFlowIdAndStageKey(ready.getId(), FlowStage.LISTING.getStageKey())
                    .orElse(null);
            if (listing != null) {
                boolean changed = false;
                if (blankOrOneOf(listing.getTitle(), "Sale listing", "Listing")) {
                    listing.setTitle("Sell");
                    changed = true;
                }
                if (blankOrOneOf(listing.getSubtitle(), "Price and list the vehicle")) {
                    listing.setSubtitle("Buyer, selling price, and date");
                    changed = true;
                }
                if (changed) {
                    pipelineStageRepository.save(listing);
                }
            }
        }
        PipelineFlow prep = pipelineFlowRepository.findByFlowKey(FLOW_PREP).orElse(null);
        if (prep == null) {
            return;
        }
        if (blankOrOneOf(prep.getDescription(),
                "Workshop jobs and yard allocation",
                "Inspection, workshop, yard, and sale assignment")) {
            prep.setDescription(FlowPipeline.PREP.getDescription());
            pipelineFlowRepository.save(prep);
        }
        PipelineStage yard = pipelineStageRepository
                .findByFlowIdAndStageKey(prep.getId(), FlowStage.YARD.getStageKey())
                .orElse(null);
        if (yard != null && blankOrOneOf(yard.getSubtitle(), "Bay, keys, inspection")) {
            yard.setSubtitle("Date and available yard");
            pipelineStageRepository.save(yard);
        }
    }

    @Transactional
    public void removePrepSaleStage() {
        PipelineFlow prep = pipelineFlowRepository.findByFlowKey(FLOW_PREP).orElse(null);
        if (prep == null) {
            return;
        }
        PipelineStage sale = pipelineStageRepository
                .findByFlowIdAndStageKey(prep.getId(), FlowStage.SALE.getStageKey())
                .orElse(null);
        if (sale == null) {
            return;
        }
        pipelineStageRepository.delete(sale);
        pipelineStageRepository.flush();
        reindex(prep.getId());
    }

    private void refreshDeclarationCopy() {
        PipelineFlow customs = pipelineFlowRepository.findByFlowKey(FLOW_CUSTOMS).orElse(null);
        if (customs == null) {
            return;
        }
        PipelineStage declaration = pipelineStageRepository
                .findByFlowIdAndStageKey(customs.getId(), FlowStage.DECLARATION.getStageKey())
                .orElse(null);
        if (declaration != null && blankOrOneOf(declaration.getTitle(), "Customs declaration")) {
            declaration.setTitle("Customs declaration(CUSDEC)");
            pipelineStageRepository.save(declaration);
        }
    }

    private void refreshImportDocumentCopy() {
        PipelineFlow importFlow = pipelineFlowRepository.findByFlowKey(FLOW_IMPORT).orElse(null);
        if (importFlow == null) {
            return;
        }
        refreshJevicCopy(pipelineStageRepository
                .findByFlowIdAndStageKey(importFlow.getId(), FlowStage.JEVIC.getStageKey())
                .orElse(null));
        refreshCoiCopy(pipelineStageRepository
                .findByFlowIdAndStageKey(importFlow.getId(), FlowStage.COI.getStageKey())
                .orElse(null));
        refreshExportCopy(pipelineStageRepository
                .findByFlowIdAndStageKey(importFlow.getId(), FlowStage.EXPORT.getStageKey())
                .orElse(null));
        refreshGradeCopy(pipelineStageRepository
                .findByFlowIdAndStageKey(importFlow.getId(), FlowStage.GRADE.getStageKey())
                .orElse(null));
    }

    private void refreshExportCopy(PipelineStage export) {
        if (export == null) {
            return;
        }
        if (blankOrOneOf(export.getSubtitle(), "English or Japanese")) {
            export.setSubtitle("Document AI");
            pipelineStageRepository.save(export);
        }
    }

    private void refreshGradeCopy(PipelineStage grade) {
        if (grade == null) {
            return;
        }
        if (blankOrOneOf(grade.getTitle(), "Grade", "Vehicle grade")) {
            grade.setTitle("Grade search");
        }
        if (blankOrOneOf(grade.getSubtitle(), "Grade", "Trim")) {
            grade.setSubtitle("Document AI");
        }
        pipelineStageRepository.save(grade);
    }

    private void refreshJevicCopy(PipelineStage jevic) {
        if (jevic == null) {
            return;
        }
        if (blankOrOneOf(jevic.getTitle(), "JEVIC certificate", "Certificate of inspection")) {
            jevic.setTitle("Odometer certificate");
        }
        if (blankOrOneOf(jevic.getSubtitle(), "Odometer certificate", "Certificate of inspection", "JEVIC")) {
            jevic.setSubtitle("Document AI");
        }
        pipelineStageRepository.save(jevic);
    }

    private void refreshCoiCopy(PipelineStage coi) {
        if (coi == null) {
            return;
        }
        if (blankOrOneOf(coi.getTitle(), "JEVIC certificate")) {
            coi.setTitle("Certificate of inspection");
        }
        if (blankOrOneOf(coi.getSubtitle(), "JEVIC certificate", "Odometer certificate")) {
            coi.setSubtitle("JEVIC");
        }
        pipelineStageRepository.save(coi);
    }

    private static boolean blankOrOneOf(String value, String... matches) {
        if (value == null || value.trim().isEmpty()) {
            return true;
        }
        for (String match : matches) {
            if (match.equalsIgnoreCase(value.trim())) {
                return true;
            }
        }
        return false;
    }

    private void reindex(Long flowId) {
        List<PipelineStage> stages = pipelineStageRepository.findByFlowIdOrdered(flowId);
        for (int i = 0; i < stages.size(); i++) {
            PipelineStage stage = stages.get(i);
            if (stage.getSortOrder() != i) {
                stage.setSortOrder(i);
                pipelineStageRepository.save(stage);
            }
        }
    }

    @Transactional
    public void placePrepInspectionFirst() {
        PipelineFlow flow = pipelineFlowRepository.findByFlowKey(FLOW_PREP).orElse(null);
        if (flow == null) {
            return;
        }
        PipelineFlow joined = pipelineFlowRepository.findByIdWithStages(flow.getId()).orElse(null);
        if (joined == null || joined.getStages().isEmpty()) {
            return;
        }
        List<PipelineStage> stages = new ArrayList<>(joined.getStages());
        stages.sort(Comparator.comparingInt(PipelineStage::getSortOrder));
        PipelineStage inspection = null;
        for (PipelineStage stage : stages) {
            if (FlowStage.INSPECTION.getStageKey().equals(stage.getStageKey())) {
                inspection = stage;
                break;
            }
        }
        if (inspection == null) {
            return;
        }
        if (FlowStage.INSPECTION.getStageKey().equals(stages.get(0).getStageKey())) {
            return;
        }
        stages.remove(inspection);
        inspection.setSortOrder(0);
        pipelineStageRepository.save(inspection);
        for (int i = 0; i < stages.size(); i++) {
            stages.get(i).setSortOrder(i + 1);
            pipelineStageRepository.save(stages.get(i));
        }
    }

    @Transactional
    public void placeSaleDetailsFirst() {
        PipelineFlow flow = pipelineFlowRepository.findByFlowKey(FLOW_READY).orElse(null);
        if (flow == null) {
            return;
        }
        PipelineFlow joined = pipelineFlowRepository.findByIdWithStages(flow.getId()).orElse(null);
        if (joined == null || joined.getStages().isEmpty()) {
            return;
        }
        List<PipelineStage> stages = new ArrayList<>(joined.getStages());
        stages.sort(Comparator.comparingInt(PipelineStage::getSortOrder));
        PipelineStage details = null;
        for (PipelineStage stage : stages) {
            if (FlowStage.DETAILS.getStageKey().equals(stage.getStageKey())) {
                details = stage;
                break;
            }
        }
        if (details == null) {
            return;
        }
        if (FlowStage.DETAILS.getStageKey().equals(stages.get(0).getStageKey())) {
            return;
        }
        stages.remove(details);
        details.setSortOrder(0);
        pipelineStageRepository.save(details);
        for (int i = 0; i < stages.size(); i++) {
            stages.get(i).setSortOrder(i + 1);
            pipelineStageRepository.save(stages.get(i));
        }
    }

    @Transactional
    public void placeBillOfLadingFirst() {
        PipelineFlow flow = pipelineFlowRepository.findByFlowKey(FLOW_CUSTOMS).orElse(null);
        if (flow == null) {
            return;
        }
        List<PipelineStage> stages = new ArrayList<>(pipelineStageRepository.findByFlowIdOrdered(flow.getId()));
        if (stages.isEmpty()) {
            return;
        }
        PipelineStage billOfLading = null;
        for (PipelineStage stage : stages) {
            if (FlowStage.BILL_OF_LADING.getStageKey().equals(stage.getStageKey())) {
                billOfLading = stage;
                break;
            }
        }
        if (billOfLading == null) {
            return;
        }
        if (FlowStage.BILL_OF_LADING.getStageKey().equals(stages.get(0).getStageKey())) {
            return;
        }
        stages.remove(billOfLading);
        billOfLading.setSortOrder(0);
        pipelineStageRepository.save(billOfLading);
        for (int i = 0; i < stages.size(); i++) {
            stages.get(i).setSortOrder(i + 1);
            pipelineStageRepository.save(stages.get(i));
        }
    }

    public List<PipelineStage> listAll(String flowKey) {
        Optional<PipelineFlow> flow = pipelineFlowRepository.findByFlowKey(flowKey);
        if (flow.isPresent()) {
            return pipelineStageRepository.findByFlowIdOrdered(flow.get().getId());
        }
        return new ArrayList<>();
    }

    public List<PipelineStage> list(String flowKey) {
        List<PipelineStage> enabled = new ArrayList<>();
        for (PipelineStage stage : listAll(flowKey)) {
            if (stage.isEnabled()) {
                enabled.add(stage);
            }
        }
        return enabled;
    }

    public List<String> keys(String flowKey) {
        List<String> keys = new ArrayList<>();
        for (PipelineStage stage : list(flowKey)) {
            keys.add(stage.getStageKey());
        }
        return keys;
    }

    public boolean isEnabled(String stageKey) {
        if (stageKey == null || stageKey.trim().isEmpty()) {
            return true;
        }
        Boolean enabled = enabledByKey.get(stageKey.trim());
        return enabled == null || enabled.booleanValue();
    }

    public int indexOf(String flowKey, String stageKey) {
        List<String> ordered = keys(flowKey);
        int index = ordered.indexOf(stageKey);
        return Math.max(index, 0);
    }

    public int size(String flowKey) {
        return keys(flowKey).size();
    }

    public int displayNumber(String flowKey, String stageKey) {
        return indexOf(flowKey, stageKey) + 1;
    }

    public String title(String flowKey, String stageKey) {
        PipelineStage stage = pipelineStageRepository
                .findByFlowIdAndStageKey(requireFlowByKey(flowKey).getId(), stageKey)
                .orElse(null);
        if (stage != null) {
            return stage.getTitle();
        }
        return stageKey;
    }

    public List<PipelineFlowGroup> flowGroups() {
        List<PipelineFlowGroup> groups = new ArrayList<>();
        List<PipelineFlow> flows = pipelineFlowRepository.findAllOrdered();
        for (PipelineFlow flow : flows) {
            groups.add(new PipelineFlowGroup(
                    flow.getId(),
                    flow.getFlowKey(),
                    flow.getTitle(),
                    flow.getDescription(),
                    flow.getIcon(),
                    pipelineStageRepository.findByFlowIdOrdered(flow.getId())
            ));
        }
        return groups;
    }

    @Transactional
    public List<PipelineStage> setEnabled(Long flowId, String stageKey, boolean enabled) {
        if (stageKey == null || stageKey.trim().isEmpty()) {
            throw new IllegalArgumentException("Stage is required.");
        }
        PipelineFlow flow = requireFlowById(flowId);
        requireEditable(flow);
        PipelineStage stage = pipelineStageRepository
                .findByFlowIdAndStageKey(flow.getId(), stageKey.trim())
                .orElseThrow(() -> new IllegalArgumentException("Unknown stage."));
        stage.setEnabled(enabled);
        pipelineStageRepository.save(stage);
        refreshEnabledLookup();
        return pipelineStageRepository.findByFlowIdOrdered(flow.getId());
    }

    public void refreshEnabledLookup() {
        Map<String, Boolean> next = new ConcurrentHashMap<String, Boolean>();
        for (PipelineStage stage : pipelineStageRepository.findAll()) {
            if (stage.getStageKey() != null) {
                next.put(stage.getStageKey(), Boolean.valueOf(stage.isEnabled()));
            }
        }
        enabledByKey = next;
        PipelineStageUtils.setStageEnabledLookup(new Function<String, Boolean>() {
            @Override
            public Boolean apply(String key) {
                return Boolean.valueOf(isEnabled(key));
            }
        });
    }

    @Transactional
    public List<PipelineStage> reorder(Long flowId, List<String> stageKeys) {
        PipelineFlow flow = requireFlowById(flowId);
        requireEditable(flow);
        List<String> expected = getStrings(flow);
        Set<String> incoming = new HashSet<>(stageKeys);
        Set<String> known = new HashSet<>(expected);
        if (!incoming.equals(known)) {
            throw new IllegalArgumentException("Stage list does not match this pipeline.");
        }
        for (int i = 0; i < stageKeys.size(); i++) {
            PipelineStage stage = pipelineStageRepository
                    .findByFlowIdAndStageKey(flow.getId(), stageKeys.get(i))
                    .orElseThrow(() -> new IllegalArgumentException("Unknown stage."));
            stage.setSortOrder(i);
            pipelineStageRepository.save(stage);
        }
        return pipelineStageRepository.findByFlowIdOrdered(flow.getId());
    }

    private static List<String> getStrings(PipelineFlow flow) {
        List<PipelineStage> existing = flow.getStages();
        List<String> expected = new ArrayList<>();
        for (PipelineStage pipelineStage : existing) {
            expected.add(pipelineStage.getStageKey());
        }
        return expected;
    }

    @Transactional
    public List<PipelineStage> reset(Long flowId) {
        PipelineFlow flow = requireFlowById(flowId);
        requireEditable(flow);
        List<DefaultStage> defaults = defaultsFor(flow.getFlowKey());
        for (int i = 0; i < defaults.size(); i++) {
            DefaultStage def = defaults.get(i);
            PipelineStage stage = pipelineStageRepository
                    .findByFlowIdAndStageKey(flow.getId(), def.stageKey)
                    .orElse(null);
            if (stage == null) {
                continue;
            }
            stage.setSortOrder(i);
            stage.setTitle(def.title);
            stage.setSubtitle(def.subtitle);
            pipelineStageRepository.save(stage);
        }
        return pipelineStageRepository.findByFlowIdOrdered(flow.getId());
    }

    //TODO:: need to check
    private void seedIfMissing(String flowKey, List<DefaultStage> defaults) {
        PipelineFlow flow = requireFlowByKey(flowKey);
        if (pipelineStageRepository.countByFlowId(flow.getId()) == 0) {
            for (int i = 0; i < defaults.size(); i++) {
                DefaultStage def = defaults.get(i);
                saveStage(flow, def, i);
            }
            return;
        }
        int nextOrder = 0;
        for (PipelineStage existing : pipelineStageRepository.findByFlowIdOrdered(flow.getId())) {
            nextOrder = Math.max(nextOrder, existing.getSortOrder() + 1);
        }
        for (DefaultStage def : defaults) {
            if (pipelineStageRepository.findByFlowIdAndStageKey(flow.getId(), def.stageKey).isPresent()) {
                continue;
            }
            saveStage(flow, def, nextOrder);
            nextOrder++;
        }
    }

    private void saveStage(PipelineFlow flow, DefaultStage def, int sortOrder) {
        PipelineStage stage = new PipelineStage();
        stage.setStageKey(def.stageKey);
        stage.setTitle(def.title);
        stage.setSubtitle(def.subtitle);
        stage.setSortOrder(sortOrder);
        stage.setEnabled(true);
        stage.setFlow(flow);
        pipelineStageRepository.save(stage);
    }

    private PipelineFlow requireFlowByKey(String flowKey) {
        if (flowKey == null || flowKey.trim().isEmpty()) {
            throw new IllegalArgumentException("Pipeline is required.");
        }
        return pipelineFlowRepository.findByFlowKey(flowKey.trim().toUpperCase())
                .orElseThrow(() -> new IllegalArgumentException("Unknown pipeline."));
    }

    private PipelineFlow requireFlowById(Long flowId) {
        if (flowId == null) {
            throw new IllegalArgumentException("Pipeline is required.");
        }
        return pipelineFlowRepository.findByIdWithStages(flowId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown pipeline."));
    }

    private void requireEditable(PipelineFlow flow) {
        if (!businessTypeService.current().isFlowEnabled(flow.getFlowKey())) {
            throw new IllegalArgumentException("That pipeline is turned off for this business type.");
        }
    }

    private static List<DefaultStage> defaultsFor(String flowKey) {
        if (FLOW_IMPORT.equals(flowKey)) {
            return defaultImport();
        }
        if (FLOW_CUSTOMS.equals(flowKey)) {
            return defaultCustoms();
        }
        if (FLOW_PREP.equals(flowKey)) {
            return defaultPrep();
        }
        if (FLOW_READY.equals(flowKey)) {
            return defaultReady();
        }
        return Collections.emptyList();
    }

    private static List<DefaultStage> defaultImport() {
        return Arrays.asList(
                new DefaultStage(FlowStage.AUCTION.getStageKey(), "Auction lot", "Japanese auction sheet"),
                new DefaultStage(FlowStage.PRESHIP.getStageKey(), "Pre-shipment", "BV inspection certificate"),
                new DefaultStage(FlowStage.EQUIPMENT.getStageKey(), "Equipment condition", "Interior, exterior, and safety"),
                new DefaultStage(FlowStage.JEVIC.getStageKey(), "Odometer certificate", "Document AI"),
                new DefaultStage(FlowStage.COI.getStageKey(), "Certificate of inspection", "JEVIC"),
                new DefaultStage(FlowStage.STANDARDS.getStageKey(), "Standards certificate", "Emission and safety"),
                new DefaultStage(FlowStage.EXPORT.getStageKey(), "Export certificate", "Document AI"),
                new DefaultStage(FlowStage.GRADE.getStageKey(), "Grade search", "Document AI"),
                new DefaultStage(FlowStage.PHOTOS.getStageKey(), "Vehicle images", "Up to 5 photos"),
                new DefaultStage(FlowStage.WORKSHEET.getStageKey(), "Working sheet", "Motor vehicle valuation")
        );
    }

    private static List<DefaultStage> defaultCustoms() {
        return Arrays.asList(
                new DefaultStage(FlowStage.BILL_OF_LADING.getStageKey(), "Bill of lading", "Ocean B/L and landing cost"),
                new DefaultStage(FlowStage.DECLARATION.getStageKey(), "Customs declaration(CUSDEC)", "Sri Lanka CUSDEC"),
                new DefaultStage(FlowStage.ASSESSMENT.getStageKey(), "Assessment notice", "ASYCUDA assessment"),
                new DefaultStage(FlowStage.CHARGE_ADVICE.getStageKey(), "Charge advice", "Port charge advice")
        );
    }

    private static List<DefaultStage> defaultPrep() {
        return Arrays.asList(
                new DefaultStage(FlowStage.INSPECTION.getStageKey(), "Inspection", "Checklist items and results"),
                new DefaultStage(FlowStage.WORKSHOP.getStageKey(), "Workshop", "Repairs, parts, completion"),
                new DefaultStage(FlowStage.YARD.getStageKey(), "Yard", "Date and available yard")
        );
    }

    private static List<DefaultStage> defaultReady() {
        return Arrays.asList(
                new DefaultStage(FlowStage.DETAILS.getStageKey(), "Details", "Vehicle details and images"),
                new DefaultStage(FlowStage.LISTING.getStageKey(), "Sell", "Buyer, selling price, and date"),
                new DefaultStage(FlowStage.REGISTRATION.getStageKey(), "Registration", "Local plate and RMV details")
        );
    }

    public static class DefaultStage {
        public final String stageKey;
        public final String title;
        public final String subtitle;

        public DefaultStage(String stageKey, String title, String subtitle) {
            this.stageKey = stageKey;
            this.title = title;
            this.subtitle = subtitle;
        }
    }

    public static NavLinks viewLinks(String chassisNo, int stageIndex, PipelineProgress progress, List<PipelineStage> stages, FlowPipeline flowPipeline) {
        String encoded = PipelineStageUtils.encode(chassisNo);
        String viewBase = flowPipeline.getCurrentBase() + encoded;
        FlowPipeline pipeline = PipelineStageUtils.nextSelectedPipeline(
                flowPipeline, PipelineStageUtils.selectedPipelinesOf(chassisNo));
        String key = stageKeyAt(stages, stageIndex);
        Set<String> skipped = PipelineStageUtils.skippedStagesOf(chassisNo);
        String prevUrl = null;
        for (int i = stageIndex - 1; i >= 0; i--) {
            String prevKey = stageKeyAt(stages, i);
            if (prevKey != null && !skipped.contains(prevKey)) {
                prevUrl = PipelineStageUtils.viewUrl(viewBase, prevKey);
                break;
            }
        }
        int nextIndex = -1;
        for (int i = stageIndex + 1; i < stages.size(); i++) {
            String candidate = stageKeyAt(stages, i);
            if (candidate != null && !skipped.contains(candidate)) {
                nextIndex = i;
                break;
            }
        }
        String nextUrl;
        String nextLabel = "Next";
        if (nextIndex >= 0) {
            String nextKey = stageKeyAt(stages, nextIndex);
            if (isStageComplete(nextKey, progress)) {
                nextUrl = PipelineStageUtils.viewUrl(viewBase, nextKey);
                nextLabel = labeled("Next · ", titleFor(nextKey), "Next");
            } else {
                nextUrl = editUrlFor(encoded, nextKey);
                nextLabel = nextUrl != null
                        ? labeled("Continue ", lower(titleFor(nextKey)), "Continue")
                        : "Next";
            }
        } else if (flowPipeline == FlowPipeline.PREP && progress.isPipelineCompleted()) {
            nextUrl = "/yards";
            nextLabel = "Yard";
        } else if (pipeline != null && progress.isPipelineCompleted()) {
            nextUrl = pipeline.getCurrentBase() + encoded;
            nextLabel = pipeline.getTitle();
        } else {
            nextUrl = null;
        }
        return new NavLinks(
                stageIndex,
                labeled((stageIndex + 1) + " · ", titleFor(key), (stageIndex + 1) + " · Stage"),
                prevUrl,
                nextUrl,
                nextLabel,
                editUrlFor(encoded, key)
        );
    }

    public static String stageKeyAt(List<PipelineStage> stages, int index) {
        String stageKeyAt = PipelineStageUtils.stageKeyAt(stages, index);
        return stageKeyAt == null ? FlowStage.AUCTION.getStageKey() : stageKeyAt;
    }

    public static boolean isStageComplete(String stageKey, PipelineProgress status) {
        return status.isStageComplete(stageKey);
    }

    public static String editUrlFor(String encodedChassis, String stageKey) {
        FlowStage stage = FlowStage.fromKey(stageKey);
        if (stage != null) {
            return stage.editUrl(encodedChassis);
        }
        return null;
    }

    public static String editUrlOrFallback(String encodedChassis, String stageKey, String fallback) {
        String url = editUrlFor(encodedChassis, stageKey);
        return url != null ? url : fallback;
    }

    private static String labeled(String prefix, String title, String fallback) {
        if (title == null || title.trim().isEmpty()) {
            return fallback;
        }
        return prefix + title;
    }

    private static String lower(String value) {
        return value != null ? value.toLowerCase() : null;
    }

    public static String titleFor(String stageKey) {
        FlowStage stage = FlowStage.fromKey(stageKey);
        if (stage != null) {
            return stage.getTitle();
        }
        return null;
    }

    public static String shortTitleFor(String stageKey) {
        FlowStage stage = FlowStage.fromKey(stageKey);
        if (stage != null) {
            return stage.getShortTitle();
        }
        return null;
    }

}
