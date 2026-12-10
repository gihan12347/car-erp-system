package com.carsale.erp.customspipeline.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.carsale.erp.customspipeline.service.CustomsProgressService;
import com.carsale.erp.customspipeline.service.CustomsDocumentService;
import com.carsale.erp.shared.model.PipelineStage;
import com.carsale.erp.shared.pipeline.*;
import com.carsale.erp.shared.service.PipelineStageService;
import com.carsale.erp.shared.utils.PipelineStageUtils;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.carsale.erp.report.ReportService;
import com.carsale.erp.shared.vehicle.Vehicle;
import com.carsale.erp.shared.dto.CustomsProgress;
import com.carsale.erp.shared.vehicle.VehicleService;
import com.carsale.erp.shared.web.ListPaging;


@Controller
@RequiredArgsConstructor
public class CustomsPipelineListController {

    private final VehicleService vehicleService;
    private final CustomsProgressService customsProgressService;
    private final CustomsDocumentService customsDocumentService;
    private final PipelineStageService pipelineStageService;
    private final ReportService reportService;

    @GetMapping("/customs")
    public String list(
            @RequestParam(value = "q", required = false) String query,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "page", required = false) String page,
            Model model
    ) {
        String selected = pipelineStatus(status);
        List<Vehicle> vehicles = customsProgressService.listEligible(query);
        List<CustomsListRow> rows = new ArrayList<>();
        for (Vehicle vehicle : vehicles) {
            CustomsProgress progress = customsProgressService.progressFor(vehicle);
            if (!matchesPipelineStatus(selected, ReportService.CUSTOMS.equals(reportService.placeOf(vehicle)), progress.isPipelineCompleted())) {
                continue;
            }
            rows.add(new CustomsListRow(vehicle, progress));
        }
        model.addAttribute("pageTitle", "Customs clearance pipeline");
        model.addAttribute("activeMenu", "customs");
        model.addAttribute("rows", ListPaging.apply(rows, page, model, "/customs"));
        model.addAttribute("pipelineStages", pipelineStageService.list(PipelineStageService.FLOW_CUSTOMS));
        model.addAttribute("pipelineKeys", pipelineStageService.keys(PipelineStageService.FLOW_CUSTOMS));
        model.addAttribute("searchQuery", query == null ? "" : query.trim());
        model.addAttribute("status", selected);
        return "customs-pipeline/list";
    }

    private static String pipelineStatus(String status) {
        if (status == null) {
            return "";
        }
        String value = status.trim().toLowerCase(Locale.ROOT);
        if ("open".equals(value) || "forward".equals(value)) {
            return value;
        }
        return "";
    }

    private static boolean matchesPipelineStatus(String selected, boolean inStage, boolean movedOn) {
        if ("open".equals(selected)) {
            return inStage;
        }
        if ("forward".equals(selected)) {
            return movedOn;
        }
        return true;
    }

    @PostMapping("/customs/{chassisNo}/skip")
    public String skip(
            @PathVariable String chassisNo,
            @RequestParam("stage") String stage,
            RedirectAttributes redirectAttributes
    ) {
        try {
            customsProgressService.skipStage(chassisNo, stage);
            redirectAttributes.addFlashAttribute("successMessage", "Stage skipped.");
            return "redirect:" + PipelineStageUtils.redirectAfterStageSave(
                    chassisNo,
                    FlowPipeline.CUSTOMS.getCurrentBase(),
                    pipelineStageService.keys(PipelineStageService.FLOW_CUSTOMS),
                    stage.trim()
            );
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            String editUrl = PipelineStageService.editUrlFor(PipelineStageUtils.encode(chassisNo), stage);
            return "redirect:" + (editUrl != null ? editUrl : "/customs");
        }
    }

    @PostMapping("/customs/{chassisNo}/delete")
    public String delete(@PathVariable String chassisNo, RedirectAttributes redirectAttributes) {
        if (vehicleService.deleteFromFlow(chassisNo, PipelineStageService.FLOW_CUSTOMS)) {
            redirectAttributes.addFlashAttribute("notice",
                    "Vehicle deleted. Its extra costs and pipeline data were also removed.");
        } else {
            redirectAttributes.addFlashAttribute("error", "Could not delete customs clearance data.");
        }
        return "redirect:/customs";
    }

    @GetMapping("/customs/{chassisNo}")
    public String view(
            @PathVariable String chassisNo,
            @RequestParam(value = "stage", required = false) String requestedStage,
            @RequestParam(value = "hub", defaultValue = "false") boolean hub,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Vehicle vehicle = vehicleService.findByChassisNo(chassisNo);
        if (vehicle == null) {
            return "redirect:/customs";
        }
        if (hub) {
            return "redirect:" + PipelineStageService.editUrlFor(
                    PipelineStageUtils.encode(chassisNo),
                    FlowStage.BILL_OF_LADING.getStageKey()
            );
        }
        if (!customsProgressService.isEligible(vehicle)) {
            redirectAttributes.addFlashAttribute("notice",
                    "Finish the import pipeline before the customs clearance pipeline.");
            return "redirect:" + customsProgressService.redirectWhenNotEligible(vehicle);
        }

        customsProgressService.syncVehicleStage(chassisNo);
        vehicle = vehicleService.findByChassisNo(chassisNo);

        CustomsProgress status = customsProgressService.progressFor(vehicle);
        List<String> customsKeys = pipelineStageService.keys(PipelineStageService.FLOW_CUSTOMS);
        List<PipelineStage> importKeys = pipelineStageService.list(PipelineStageService.FLOW_CUSTOMS);
        int stageIndex = PipelineStageUtils.clampStageIndex(
                PipelineStageUtils.parseStageIndex(customsKeys, requestedStage),
                status,
                customsKeys
        );
        String stageKey = PipelineStageUtils.stageKeyAt(importKeys, stageIndex);
        if (stageKey == null) {
            return "redirect:/customs";
        }
        if (PipelineStageUtils.isIncomplete(stageKey, status)) {
            String editUrl = PipelineStageService.editUrlFor(PipelineStageUtils.encode(chassisNo), stageKey);
            if (editUrl != null) {
                return "redirect:" + editUrl;
            }
        }
        NavLinks nav = PipelineStageService.viewLinks(chassisNo, stageIndex, status, importKeys, FlowPipeline.CUSTOMS);
        model.addAttribute("pageTitle", nav.getStageLabel());
        model.addAttribute("activeMenu", "customs");
        model.addAttribute("vehicle", vehicle);
        model.addAttribute("clearance", customsDocumentService.findByChassisNo(chassisNo));
        model.addAttribute("clearanceComplete", status.isPipelineCompleted());
        model.addAttribute("stageIndex", stageIndex);
        model.addAttribute("stageKey", stageKey);
        model.addAttribute("stageNav", nav);
        PipelineStageUtils.addPipelineFlags(model, status);
        return "customs-pipeline/detail";
    }

    @Getter
    @AllArgsConstructor
    public static final class CustomsListRow {
        private final Vehicle vehicle;
        private final CustomsProgress status;
    }
}
