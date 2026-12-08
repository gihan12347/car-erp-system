package com.carsale.erp.shared.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.annotation.PostConstruct;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import com.carsale.erp.customspipeline.service.CustomsProgressService;
import com.carsale.erp.importpipeline.service.ImportProgressService;
import com.carsale.erp.importpipeline.util.ImportStageSave;
import com.carsale.erp.preparationpipeline.service.PreparationProgressService;
import com.carsale.erp.shared.model.PipelineStage;
import com.carsale.erp.shared.pipeline.FlowStage;
import com.carsale.erp.shared.utils.PipelineStageUtils;
import com.carsale.erp.shared.vehicle.Vehicle;
import com.carsale.erp.shared.vehicle.VehicleIntake;
import com.carsale.erp.shared.vehicle.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class IntakePlanService {

    static final String KIND = "intakePlanKind";
    static final String IMPORT = "intakePlanImport";
    static final String CUSTOMS = "intakePlanCustoms";
    static final String PREP = "intakePlanPrep";
    static final String STAGES = "intakePlanStages";

    private static final Set<String> NEW_LOT_STAGES = new HashSet<String>(Arrays.asList(
            FlowStage.AUCTION.getStageKey(),
            FlowStage.PRESHIP.getStageKey(),
            FlowStage.EQUIPMENT.getStageKey(),
            FlowStage.JEVIC.getStageKey(),
            FlowStage.COI.getStageKey(),
            FlowStage.STANDARDS.getStageKey(),
            FlowStage.EXPORT.getStageKey(),
            FlowStage.GRADE.getStageKey(),
            FlowStage.PHOTOS.getStageKey()
    ));

    private final HttpServletRequest request;
    private final VehicleRepository vehicleRepository;
    private final ImportProgressService importProgressService;
    private final CustomsProgressService customsProgressService;
    private final PreparationProgressService preparationProgressService;
    private final PipelineStageService pipelineStageService;

    public void remember(String intake, boolean importOn, boolean customsOn, boolean prepOn, String stagesParam) {
        Set<String> stages = stagesParam == null ? null : parseStageSelection(stagesParam);
        if (stages != null) {
            importOn = importOn && containsAny(stages, PipelineStageUtils.IMPORT_STAGE_KEYS);
            customsOn = customsOn && containsAny(stages, PipelineStageUtils.CUSTOMS_STAGE_KEYS);
            prepOn = prepOn && containsAny(stages, PipelineStageUtils.PREP_STAGE_KEYS);
        }
        HttpSession session = request.getSession();
        session.setAttribute(KIND, normalizeKind(intake));
        session.setAttribute(IMPORT, importOn);
        session.setAttribute(CUSTOMS, customsOn);
        session.setAttribute(PREP, prepOn);
        if (stages == null) {
            session.removeAttribute(STAGES);
        } else {
            session.setAttribute(STAGES, SkippedStageService.join(stages));
        }
    }

    public boolean hasPlan() {
        return kind() != null;
    }

    public boolean importSelected() {
        return flag(IMPORT, true);
    }

    @PostConstruct
    void registerPipelineLookup() {
        PipelineStageUtils.setSelectedPipelinesLookup(chassis -> {
            Vehicle vehicle = vehicleRepository.findById(chassis.trim()).orElse(null);
            return vehicle == null ? null : vehicle.getSelectedPipelines();
        });
        PipelineStageUtils.setSkippedStagesLookup(chassis -> {
            Vehicle vehicle = vehicleRepository.findById(chassis.trim()).orElse(null);
            if (vehicle == null) {
                return Collections.emptySet();
            }
            return SkippedStageService.parse(vehicle.getSkippedStages());
        });
        ImportStageSave.onVehicleCreated(this::applyIfPending);
    }

    /**
     * Enabled import stages the new-lot form should open, in pipeline order.
     * A null section list keeps every enabled stage.
     */
    public List<PipelineStage> stagesForNewLot(List<PipelineStage> enabled) {
        if (enabled == null) {
            return Collections.emptyList();
        }
        Set<String> selected = selectedStages();
        if (selected == null || !importSelected()) {
            return enabled;
        }
        List<PipelineStage> kept = new ArrayList<PipelineStage>();
        for (PipelineStage stage : enabled) {
            if (stage.getStageKey() != null && selected.contains(stage.getStageKey())) {
                kept.add(stage);
            }
        }
        return kept.isEmpty() ? enabled : kept;
    }

    public String pendingSkipToken() {
        if (!hasPlan()) {
            return "|";
        }
        StringBuilder token = new StringBuilder("|");
        for (String key : plannedSkips()) {
            token.append(key).append('|');
        }
        return token.toString();
    }

    /**
     * Stages that stay in the pipeline. Left-out sections are omitted so the
     * first open step and every later step follow the selected order.
     */
    public List<PipelineStage> openStages(String flowKey, String chassisNo) {
        List<PipelineStage> stages = pipelineStageService.list(flowKey);
        Set<String> skipped = skippedFor(chassisNo);
        if (skipped.isEmpty()) {
            return stages;
        }
        List<PipelineStage> open = new ArrayList<PipelineStage>();
        for (PipelineStage stage : stages) {
            if (stage.getStageKey() != null && !skipped.contains(stage.getStageKey())) {
                open.add(stage);
            }
        }
        return open.isEmpty() ? stages : open;
    }

    public List<String> openKeys(String flowKey, String chassisNo) {
        List<String> keys = new ArrayList<String>();
        for (PipelineStage stage : openStages(flowKey, chassisNo)) {
            if (stage.getStageKey() != null) {
                keys.add(stage.getStageKey());
            }
        }
        return keys;
    }

    public int openStep(String flowKey, String stageKey, String chassisNo) {
        List<PipelineStage> open = openStages(flowKey, chassisNo);
        for (int i = 0; i < open.size(); i++) {
            if (stageKey != null && stageKey.equals(open.get(i).getStageKey())) {
                return i + 1;
            }
        }
        return 1;
    }

    public boolean pipelineSelected(String chassisNo, String token) {
        if (chassisNo != null && !chassisNo.trim().isEmpty()) {
            Vehicle vehicle = vehicleRepository.findById(chassisNo.trim()).orElse(null);
            if (vehicle != null) {
                return pipelineSelected(vehicle, token);
            }
        }
        if (hasPlan()) {
            return sessionFlag(token);
        }
        return true;
    }

    public boolean pipelineSelected(Vehicle vehicle, String token) {
        if (vehicle != null && vehicle.getSelectedPipelines() != null) {
            return PipelineStageUtils.containsToken(vehicle.getSelectedPipelines(), token);
        }
        if (hasPlan()) {
            return sessionFlag(token);
        }
        return true;
    }

    /**
     * Pipeline stepper shown on vehicle details. Import stays when that pipeline
     * was chosen. Otherwise customs wins over preparation, and preparation is
     * shown only when customs was left out.
     */
    public String basicsNav(Vehicle vehicle) {
        if (pipelineSelected(vehicle, "import") && !usesBasics(vehicle)) {
            return "import";
        }
        if (pipelineSelected(vehicle, "customs")) {
            return "customs";
        }
        if (pipelineSelected(vehicle, "prep")) {
            return "prep";
        }
        return "details";
    }

    public String startPath() {
        String intake = kind() == null ? "company" : kind();
        if ("personal".equals(intake)) {
            return "/customers/new";
        }
        if (!importSelected() || !startsOnImportForm()) {
            return "/vehicle/basics/new?intake=" + intake;
        }
        return "/auction/new?intake=" + intake;
    }

    public String afterCustomerPath(Long customerId) {
        if (hasPlan() && (!importSelected() || !startsOnImportForm())) {
            return "/vehicle/basics/new?customer=" + customerId;
        }
        return "/auction/new?customer=" + customerId;
    }

    public boolean usesBasics(String chassisNo) {
        if (chassisNo == null || chassisNo.trim().isEmpty()) {
            return false;
        }
        Vehicle vehicle = vehicleRepository.findById(chassisNo.trim()).orElse(null);
        return usesBasics(vehicle);
    }

    public static boolean usesBasics(Vehicle vehicle) {
        if (vehicle == null || vehicle.getSelectedPipelines() == null) {
            return false;
        }
        return !vehicle.getSelectedPipelines().contains("import");
    }

    public String destinationAfterBasics(String chassisNo) {
        Vehicle vehicle = vehicleRepository.findById(chassisNo.trim()).orElse(null);
        String encoded = PipelineStageUtils.encode(chassisNo.trim());
        String selected = vehicle == null ? null : vehicle.getSelectedPipelines();
        if (selected != null && PipelineStageUtils.containsToken(selected, "import")) {
            String importStage = editUrlForFirstOpen(chassisNo.trim(), PipelineStageService.FLOW_IMPORT);
            if (importStage != null) {
                return importStage;
            }
        }
        if (selected != null && selected.contains("customs")) {
            return "/customs/" + encoded;
        }
        if (selected != null && selected.contains("prep")) {
            return "/workshop-yard/" + encoded;
        }
        return "/import/" + encoded;
    }

    @Transactional
    public void applyIfPending(String chassisNo) {
        if (!hasPlan() || chassisNo == null || chassisNo.trim().isEmpty()) {
            return;
        }
        Vehicle vehicle = vehicleRepository.findById(chassisNo.trim()).orElse(null);
        if (vehicle == null) {
            return;
        }
        if (vehicle.getSelectedPipelines() != null) {
            clear();
            return;
        }
        boolean importOn = flag(IMPORT, true);
        boolean customsOn = flag(CUSTOMS, true);
        boolean prepOn = flag(PREP, true);
        vehicle.setSelectedPipelines(encode(importOn, customsOn, prepOn));
        if (vehicle.getIntake() == null) {
            vehicle.setIntake(intakeFor(kind()));
        }
        Set<String> skipped = SkippedStageService.parse(vehicle.getSkippedStages());
        skipped.addAll(keysToSkip(importOn, customsOn, prepOn, selectedStages()));
        vehicle.setSkippedStages(SkippedStageService.join(skipped));
        vehicleRepository.save(vehicle);
        clear();
        advance(vehicle.getChassisNo());
    }

    static String encode(boolean importOn, boolean customsOn, boolean prepOn) {
        if (!importOn && !customsOn && !prepOn) {
            return "-";
        }
        StringBuilder stored = new StringBuilder();
        append(stored, importOn, "import");
        append(stored, customsOn, "customs");
        append(stored, prepOn, "prep");
        return stored.toString();
    }

    static Set<String> keysToSkip(boolean importOn, boolean customsOn, boolean prepOn) {
        return keysToSkip(importOn, customsOn, prepOn, null);
    }

    /**
     * Stages left out of the plan. A null section list skips only whole pipelines.
     * An explicit list also skips sections that were not chosen inside a pipeline that stays on.
     */
    static Set<String> keysToSkip(boolean importOn, boolean customsOn, boolean prepOn, Set<String> selectedStages) {
        Set<String> keys = new LinkedHashSet<String>();
        addSkipped(keys, importOn, PipelineStageUtils.IMPORT_STAGE_KEYS, selectedStages);
        addSkipped(keys, customsOn, PipelineStageUtils.CUSTOMS_STAGE_KEYS, selectedStages);
        addSkipped(keys, prepOn, PipelineStageUtils.PREP_STAGE_KEYS, selectedStages);
        return keys;
    }

    private static void addSkipped(Set<String> keys, boolean pipelineOn, List<String> stageKeys, Set<String> selectedStages) {
        if (!pipelineOn) {
            keys.addAll(stageKeys);
            return;
        }
        if (selectedStages == null) {
            return;
        }
        for (String key : stageKeys) {
            if (!selectedStages.contains(key)) {
                keys.add(key);
            }
        }
    }

    private void advance(String chassisNo) {
        importProgressService.syncVehicleStage(chassisNo);
        Vehicle vehicle = vehicleRepository.findById(chassisNo).orElse(null);
        if (vehicle == null || !importProgressService.progressFor(vehicle).isPipelineCompleted()) {
            return;
        }
        customsProgressService.syncVehicleStage(chassisNo);
        vehicle = vehicleRepository.findById(chassisNo).orElse(null);
        if (vehicle == null || !customsProgressService.progressFor(vehicle).isPipelineCompleted()) {
            return;
        }
        preparationProgressService.syncVehicleStage(chassisNo);
    }

    private void clear() {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return;
        }
        session.removeAttribute(KIND);
        session.removeAttribute(IMPORT);
        session.removeAttribute(CUSTOMS);
        session.removeAttribute(PREP);
        session.removeAttribute(STAGES);
    }

    private String kind() {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute(KIND);
        return value instanceof String ? (String) value : null;
    }

    private boolean sessionFlag(String token) {
        if ("import".equals(token)) {
            return flag(IMPORT, false);
        }
        if ("customs".equals(token)) {
            return flag(CUSTOMS, false);
        }
        if ("prep".equals(token)) {
            return flag(PREP, false);
        }
        return false;
    }

    private Set<String> plannedSkips() {
        return keysToSkip(importSelected(), flag(CUSTOMS, false), flag(PREP, false), selectedStages());
    }

    private Set<String> skippedFor(String chassisNo) {
        if (chassisNo != null && !chassisNo.trim().isEmpty()) {
            return PipelineStageUtils.skippedStagesOf(chassisNo.trim());
        }
        if (!hasPlan()) {
            return Collections.emptySet();
        }
        return plannedSkips();
    }

    private Set<String> selectedStages() {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute(STAGES);
        if (!(value instanceof String)) {
            return null;
        }
        return SkippedStageService.parse((String) value);
    }

    private boolean startsOnImportForm() {
        Set<String> selected = selectedStages();
        if (selected == null) {
            return true;
        }
        for (String key : pipelineStageService.keys(PipelineStageService.FLOW_IMPORT)) {
            if (!selected.contains(key)) {
                continue;
            }
            return NEW_LOT_STAGES.contains(key);
        }
        return false;
    }

    private String editUrlForFirstOpen(String chassisNo, String flowKey) {
        Vehicle vehicle = vehicleRepository.findById(chassisNo).orElse(null);
        Set<String> skipped = vehicle == null
                ? Collections.<String>emptySet()
                : SkippedStageService.parse(vehicle.getSkippedStages());
        String encoded = PipelineStageUtils.encode(chassisNo);
        for (String key : pipelineStageService.keys(flowKey)) {
            if (skipped.contains(key)) {
                continue;
            }
            String url = PipelineStageService.editUrlFor(encoded, key);
            if (url != null) {
                return url;
            }
        }
        return null;
    }

    private static Set<String> parseStageSelection(String stagesParam) {
        Set<String> stages = new LinkedHashSet<String>();
        if (stagesParam == null) {
            return stages;
        }
        for (String part : stagesParam.split(",")) {
            String key = SkippedStageService.canonical(part);
            if (key != null) {
                stages.add(key);
            }
        }
        return stages;
    }

    private static boolean containsAny(Set<String> selected, Collection<String> keys) {
        for (String key : keys) {
            if (selected.contains(key)) {
                return true;
            }
        }
        return false;
    }

    private boolean flag(String name, boolean fallback) {
        if (kind() == null) {
            return fallback;
        }
        Object value = request.getSession(false).getAttribute(name);
        return Boolean.TRUE.equals(value);
    }

    private static void append(StringBuilder stored, boolean on, String token) {
        if (!on) {
            return;
        }
        if (stored.length() > 0) {
            stored.append(',');
        }
        stored.append(token);
    }

    private static String normalizeKind(String intake) {
        if (intake == null) {
            return "company";
        }
        String key = intake.trim().toLowerCase();
        if ("personal".equals(key) || "local".equals(key) || "company".equals(key)) {
            return key;
        }
        return "company";
    }

    private static VehicleIntake intakeFor(String kind) {
        if ("personal".equals(kind)) {
            return VehicleIntake.PERSONAL_IMPORT;
        }
        if ("local".equals(kind)) {
            return VehicleIntake.LOCAL_UNREGISTERED;
        }
        return VehicleIntake.COMPANY_IMPORT;
    }
}
