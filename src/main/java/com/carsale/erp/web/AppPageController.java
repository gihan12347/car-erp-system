package com.carsale.erp.web;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.carsale.erp.report.DashboardService;
import com.carsale.erp.shared.vehicle.Vehicle;
import com.carsale.erp.shared.web.ListPaging;
import com.carsale.erp.shared.document.InlineDocumentResponse;
import com.carsale.erp.shared.settings.BusinessProfile;
import com.carsale.erp.shared.settings.BusinessProfileService;
import com.carsale.erp.shared.settings.BusinessType;
import com.carsale.erp.shared.settings.BusinessTypeService;
import com.carsale.erp.shared.settings.SalesContactService;

@Controller
@RequiredArgsConstructor
public class AppPageController {

    private final DashboardService dashboardService;
    private final BusinessTypeService businessTypeService;
    private final SalesContactService salesContactService;
    private final BusinessProfileService businessProfileService;

    @GetMapping("/")
    public String home() {
        return "redirect:/dashboard";
    }

    @GetMapping("/dashboard")
    public String dashboard(
            @RequestParam(value = "period", required = false) String period,
            @RequestParam(value = "page", defaultValue = "1") int page,
            Model model
    ) {
        model.addAttribute("pageTitle", "Dashboard");
        model.addAttribute("activeMenu", "dashboard");
        model.addAttribute("dash", dashboardService.build(period, page));
        return "dashboard";
    }

    @GetMapping("/configuration")
    public String configuration(Model model) {
        model.addAttribute("pageTitle", "Configuration");
        model.addAttribute("activeMenu", "configuration");
        return "configuration";
    }

    @GetMapping("/configuration/business")
    public String businessDetails(Model model) {
        model.addAttribute("pageTitle", "Business details");
        model.addAttribute("activeMenu", "configuration");
        return "configuration-business";
    }

    @GetMapping("/configuration/business-logo")
    public ResponseEntity<Resource> businessLogo() throws IOException {
        BusinessProfile profile = businessProfileService.current();
        Resource resource = businessProfileService.loadLogo(profile);
        if (resource == null || !profile.isHasLogo()) {
            return ResponseEntity.notFound().build();
        }
        return InlineDocumentResponse.of(
                resource,
                profile.getLogoStoredName(),
                BusinessProfileService.contentTypeFor(profile.getLogoStoredName())
        );
    }

    @PostMapping("/configuration/business-details")
    public String saveBusinessDetails(
            @RequestParam(value = "businessName", required = false) String businessName,
            @RequestParam(value = "logo", required = false) MultipartFile logo,
            @RequestParam(value = "removeLogo", required = false) String removeLogo,
            RedirectAttributes redirectAttributes
    ) {
        try {
            businessProfileService.save(businessName, logo, removeLogo != null);
            redirectAttributes.addFlashAttribute("successMessage", "Business details saved.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (IOException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", "The logo could not be saved. Try a smaller image.");
        }
        return "redirect:/configuration/business";
    }

    @PostMapping("/configuration/business-type")
    public String saveBusinessType(
            @RequestParam("businessType") String businessType,
            RedirectAttributes redirectAttributes
    ) {
        try {
            businessTypeService.save(BusinessType.parse(businessType));
            redirectAttributes.addFlashAttribute("successMessage", "Business type saved.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/configuration/business";
    }

    @PostMapping("/configuration/sales-contact")
    public String saveSalesContact(
            @RequestParam(value = "phone", required = false) String phone,
            @RequestParam(value = "whatsapp", required = false) String whatsapp,
            RedirectAttributes redirectAttributes
    ) {
        try {
            salesContactService.save(phone, whatsapp);
            redirectAttributes.addFlashAttribute("successMessage", "Sales contact saved.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/configuration/business";
    }

    @GetMapping("/stock")
    public String stock(
            @RequestParam(value = "period", required = false) String period,
            @RequestParam(value = "scope", required = false) String scope,
            @RequestParam(value = "q", required = false) String query,
            @RequestParam(value = "page", required = false) String page,
            Model model
    ) {
        String selected = stockScope(scope);
        DashboardService.StockBoard board = dashboardService.stockBoard(period, selected);
        String search = query == null ? "" : query.trim();
        model.addAttribute("pageTitle", stockTitle(selected));
        model.addAttribute("listTitle", stockTitle(selected));
        model.addAttribute("emptyLead", stockEmpty(selected));
        model.addAttribute("activeMenu", "dashboard");
        model.addAttribute("period", board.getPeriod());
        model.addAttribute("periodLabel", board.getPeriodLabel());
        model.addAttribute("scope", selected);
        model.addAttribute("rows", ListPaging.apply(filterStock(board.getRows(), search), page, model, "/stock"));
        model.addAttribute("searchQuery", search);
        return "stock/list";
    }

    private static String stockScope(String scope) {
        if (scope == null) {
            return "";
        }
        String value = scope.trim().toLowerCase(Locale.ROOT);
        if ("available".equals(value) || "import".equals(value) || "customs".equals(value) || "preparation".equals(value)) {
            return value;
        }
        return "";
    }

    private static String stockTitle(String scope) {
        if ("available".equals(scope)) {
            return "Available";
        }
        if ("import".equals(scope)) {
            return "Import";
        }
        if ("customs".equals(scope)) {
            return "Customs";
        }
        if ("preparation".equals(scope)) {
            return "In workshop";
        }
        return "Total vehicles";
    }

    private static String stockEmpty(String scope) {
        if ("available".equals(scope)) {
            return "No vehicles in the yard or on a sale floor.";
        }
        if ("import".equals(scope)) {
            return "No vehicles in the import stage.";
        }
        if ("customs".equals(scope)) {
            return "No vehicles in clearance.";
        }
        if ("preparation".equals(scope)) {
            return "No vehicles in preparation.";
        }
        return "No vehicles in this period.";
    }

    private static List<DashboardService.StockVehicle> filterStock(
            List<DashboardService.StockVehicle> rows,
            String search
    ) {
        if (search == null || search.isEmpty()) {
            return rows;
        }
        String needle = search.toLowerCase(Locale.ROOT);
        List<DashboardService.StockVehicle> matched = new ArrayList<DashboardService.StockVehicle>();
        for (DashboardService.StockVehicle row : rows) {
            if (stockMatches(row, needle)) {
                matched.add(row);
            }
        }
        return matched;
    }

    private static boolean stockMatches(DashboardService.StockVehicle row, String needle) {
        Vehicle vehicle = row.getVehicle();
        return contains(vehicle.getChassisNo(), needle)
                || contains(vehicle.getStockNo(), needle)
                || contains(vehicle.getMake(), needle)
                || contains(vehicle.getModel(), needle)
                || contains(vehicle.getYearValue(), needle)
                || contains(vehicle.getFuel(), needle)
                || contains(vehicle.getEngineCc(), needle)
                || contains(row.getStatusLabel(), needle);
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    @GetMapping("/vehicles")
    public String legacyVehicles() {
        return "redirect:/auction";
    }

    @GetMapping("/vehicles/{id}")
    public String legacyVehicleDetail(@PathVariable Long id) {
        return "redirect:/import/" + id;
    }

    @GetMapping("/vehicles/{id}/edit")
    public String legacyVehicleEdit(@PathVariable Long id) {
        return "redirect:/auction/" + id + "/edit";
    }

    @GetMapping("/vehicles/new")
    public String legacyVehicleNew() {
        return "redirect:/auction/new";
    }

    @GetMapping("/sales")
    public String sales(Model model) {
        return module(model, "Sales", "sales", "fa-tags",
                "Quotations, invoices, and completed vehicle sales.");
    }

    @GetMapping("/finance")
    public String finance(Model model) {
        return module(model, "Finance", "finance", "fa-coins",
                "Costs, payments, and profit on each vehicle.");
    }

    @GetMapping("/documents")
    public String documents(Model model) {
        return module(model, "Documents", "documents", "fa-file-lines",
                "Export certificates, bills of lading, and sale papers.");
    }

    @GetMapping("/profile")
    public String profile() {
        return "redirect:/settings";
    }

    private String module(Model model, String title, String key, String icon, String description) {
        model.addAttribute("pageTitle", title);
        model.addAttribute("activeMenu", key);
        model.addAttribute("pageIcon", icon);
        model.addAttribute("pageDescription", description);
        return "module";
    }
}
