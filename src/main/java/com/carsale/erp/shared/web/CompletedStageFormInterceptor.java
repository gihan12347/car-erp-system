package com.carsale.erp.shared.web;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.carsale.erp.customspipeline.service.CustomsProgressService;
import com.carsale.erp.importpipeline.service.ImportProgressService;
import com.carsale.erp.preparationpipeline.service.PreparationProgressService;
import com.carsale.erp.shared.pipeline.FlowPipeline;
import com.carsale.erp.shared.pipeline.FlowStage;
import com.carsale.erp.shared.service.PipelineStageService;
import com.carsale.erp.shared.utils.PipelineStageUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.UriUtils;

/**
 * A finished stage opens its review. The form stays available only when the stage
 * is still open, or when the review's Edit link asks for it with {@code edit=1}.
 */
@Component
public class CompletedStageFormInterceptor implements HandlerInterceptor {

    private static final Pattern AUCTION_FORM = Pattern.compile("^/auction/([^/]+)/edit/?$");
    private static final Pattern STAGE_FORM = Pattern.compile(
            "^/(shipping|equipment|jevic|coi|standards|export|grade|photos|worksheet|declaration|bl|assessment|workshop|inspection|yard|sale)/([^/]+)/?$"
    );

    private final ImportProgressService importProgressService;
    private final CustomsProgressService customsProgressService;
    private final PreparationProgressService preparationProgressService;
    private final PipelineStageService pipelineStageService;

    public CompletedStageFormInterceptor(
            ImportProgressService importProgressService,
            CustomsProgressService customsProgressService,
            PreparationProgressService preparationProgressService,
            PipelineStageService pipelineStageService
    ) {
        this.importProgressService = importProgressService;
        this.customsProgressService = customsProgressService;
        this.preparationProgressService = preparationProgressService;
        this.pipelineStageService = pipelineStageService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!"GET".equalsIgnoreCase(request.getMethod()) || isExplicitEdit(request)) {
            return true;
        }
        String path = pathWithinApplication(request);
        FlowStage stage = null;
        String chassis = null;
        Matcher auction = AUCTION_FORM.matcher(path);
        if (auction.matches()) {
            stage = FlowStage.AUCTION;
            chassis = decode(auction.group(1));
        } else {
            Matcher stageForm = STAGE_FORM.matcher(path);
            if (stageForm.matches()) {
                stage = stageForPath("/" + stageForm.group(1) + "/");
                chassis = decode(stageForm.group(2));
            }
        }
        if (stage == null || chassis == null || chassis.trim().isEmpty() || "new".equalsIgnoreCase(chassis.trim())) {
            return true;
        }
        String flowKey = flowKey(stage);
        if (flowKey == null) {
            return true;
        }
        List<String> keys = pipelineStageService.keys(flowKey);
        if (keys == null || !keys.contains(stage.getStageKey()) || !isComplete(flowKey, chassis, stage.getStageKey())) {
            return true;
        }
        String encoded = PipelineStageUtils.encode(chassis.trim());
        String view = FlowPipeline.valueOf(flowKey).getCurrentBase() + encoded + "?stage=" + stage.getStageKey();
        response.sendRedirect(request.getContextPath() + view);
        return false;
    }

    private static boolean isExplicitEdit(HttpServletRequest request) {
        String edit = request.getParameter("edit");
        return "1".equals(edit) || "true".equalsIgnoreCase(edit);
    }

    private static String pathWithinApplication(HttpServletRequest request) {
        String path = request.getRequestURI();
        String context = request.getContextPath();
        if (context != null && !context.isEmpty() && path.startsWith(context)) {
            path = path.substring(context.length());
        }
        return path;
    }

    private static String decode(String value) {
        return UriUtils.decode(value, StandardCharsets.UTF_8);
    }

    private static FlowStage stageForPath(String urlPath) {
        for (FlowStage candidate : FlowStage.values()) {
            if (candidate.getUrlPath().equals(urlPath)) {
                return candidate;
            }
        }
        return null;
    }

    private static String flowKey(FlowStage stage) {
        String key = stage.getStageKey();
        if (PipelineStageUtils.IMPORT_STAGE_KEYS.contains(key)) {
            return PipelineStageService.FLOW_IMPORT;
        }
        if (PipelineStageUtils.CUSTOMS_STAGE_KEYS.contains(key)) {
            return PipelineStageService.FLOW_CUSTOMS;
        }
        if (PipelineStageUtils.PREP_STAGE_KEYS.contains(key) || stage == FlowStage.SALE) {
            return PipelineStageService.FLOW_PREP;
        }
        return null;
    }

    private boolean isComplete(String flowKey, String chassis, String stageKey) {
        if (PipelineStageService.FLOW_IMPORT.equals(flowKey)) {
            return importProgressService.isStageSatisfied(chassis, stageKey);
        }
        if (PipelineStageService.FLOW_CUSTOMS.equals(flowKey)) {
            return customsProgressService.isStageSatisfied(chassis, stageKey);
        }
        if (PipelineStageService.FLOW_PREP.equals(flowKey)) {
            return preparationProgressService.isStageSatisfied(chassis, stageKey);
        }
        return false;
    }
}
