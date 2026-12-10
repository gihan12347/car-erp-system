package com.carsale.erp.report;

import lombok.RequiredArgsConstructor;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import lombok.Getter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriUtils;

import com.fasterxml.jackson.databind.ObjectMapper;

import com.carsale.erp.customspipeline.model.CustomsDocument;
import com.carsale.erp.customspipeline.repository.CustomsDocumentRepository;
import com.carsale.erp.preparationpipeline.model.WorkshopJob;
import com.carsale.erp.preparationpipeline.model.YardBay;
import com.carsale.erp.preparationpipeline.model.YardRecord;
import com.carsale.erp.preparationpipeline.repository.WorkshopJobRepository;
import com.carsale.erp.preparationpipeline.repository.YardRecordRepository;
import com.carsale.erp.preparationpipeline.service.YardBayService;
import com.carsale.erp.readypipeline.model.SaleListing;
import com.carsale.erp.readypipeline.model.SaleLocation;
import com.carsale.erp.readypipeline.repository.SaleListingRepository;
import com.carsale.erp.readypipeline.service.SaleLocationService;
import com.carsale.erp.readypipeline.util.Period;
import com.carsale.erp.shared.pipeline.PipelineResumeService;
import com.carsale.erp.shared.vehicle.Vehicle;
import com.carsale.erp.shared.vehicle.VehicleExtraCost;
import com.carsale.erp.shared.vehicle.VehicleExtraCostRepository;
import com.carsale.erp.shared.vehicle.VehicleService;
import com.carsale.erp.shared.vehicle.VehicleTotalCost;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final int TABLE_LIMIT = 8;
    static final int STOCK_PAGE_SIZE = 4;

    private final ReportService reportService;
    private final SaleLocationService saleLocationService;
    private final YardBayService yardBayService;
    private final VehicleService vehicleService;
    private final SaleListingRepository saleListingRepository;
    private final YardRecordRepository yardRecordRepository;
    private final CustomsDocumentRepository customsDocumentRepository;
    private final WorkshopJobRepository workshopJobRepository;
    private final VehicleExtraCostRepository vehicleExtraCostRepository;
    private final PipelineResumeService pipelineResumeService;


    @Transactional(readOnly = true)
    public DashboardPage build(String rawPeriod) {
        return build(rawPeriod, 1);
    }

    @Transactional(readOnly = true)
    public DashboardPage build(String rawPeriod, int rawPage) {
        final String period = normalizePeriod(rawPeriod);
        ReportService.ReportPage report = reportService.build(null, ReportService.ALL);
        List<SaleLocation> locations = saleLocationService.listAll();

        BigDecimal stockCost = BigDecimal.ZERO;
        BigDecimal listedAsking = BigDecimal.ZERO;
        BigDecimal listedSpread = BigDecimal.ZERO;
        int listedMissingPrice = 0;
        BigDecimal soldRevenue = BigDecimal.ZERO;
        BigDecimal soldCost = BigDecimal.ZERO;
        BigDecimal grossMargin = BigDecimal.ZERO;
        int soldPriced = 0;
        int soldMissingPrice = 0;
        int marginCount = 0;
        boolean anyStockCost = false;
        boolean anyListedAsking = false;
        boolean anyListedSpread = false;
        boolean anySoldRevenue = false;

        Map<String, Integer> soldByLocation = new HashMap<>();
        Map<String, BigDecimal> soldValueByLocation = new HashMap<>();
        List<SaleLine> openLines = new ArrayList<>();
        List<SaleLine> soldLines = new ArrayList<>();

        int importCount = 0;
        int customsCount = 0;
        int preparationCount = 0;
        int readyCount = 0;
        int listedCount = 0;
        int soldCount = 0;
        Map<String, Integer> makeCounts = new HashMap<>();
        Map<String, Vehicle> vehiclesByChassis = vehiclesByChassis();
        Map<String, CustomsDocument> customsByChassis = customsByChassis();
        Map<String, WorkshopJob> jobsByChassis = jobsByChassis();
        Map<String, BigDecimal> extrasByChassis = extrasByChassis();
        Map<String, String> arrivalByChassis = arrivalByChassis();
        List<ReportService.ReportRow> periodRows = new ArrayList<>();

        for (ReportService.ReportRow row : report.getRows()) {
            if (!inDashboardPeriod(row.getListedOn(), period)) {
                continue;
            }
            periodRows.add(row);
            boolean sold = ReportService.SOLD.equals(row.getSection());
            boolean listed = ReportService.LISTED.equals(row.getSection());
            if (ReportService.IMPORT.equals(row.getSection())) {
                importCount++;
            } else if (ReportService.CUSTOMS.equals(row.getSection())) {
                customsCount++;
            } else if (ReportService.PREPARATION.equals(row.getSection())) {
                preparationCount++;
            } else if (ReportService.READY.equals(row.getSection())) {
                readyCount++;
            } else if (listed) {
                listedCount++;
            } else if (sold) {
                soldCount++;
            }
            Vehicle vehicle = vehiclesByChassis.get(row.getChassisNo());
            String makeName = vehicle == null ? "Unknown" : blank(vehicle.getMake(), "Unknown");
            makeCounts.compute(makeName, (k, makeSoFar) -> makeSoFar == null ? 1 : makeSoFar + 1);
            BigDecimal landing = row.getLandingAmount();
            BigDecimal asking = row.getAskingAmount();
            BigDecimal advertised = row.getAdvertisedAmount();
            BigDecimal salePrice = advertised != null ? advertised : asking;

            if (listed) {
                if (asking == null) {
                    listedMissingPrice++;
                } else {
                    listedAsking = listedAsking.add(asking);
                    anyListedAsking = true;
                    if (landing != null) {
                        listedSpread = listedSpread.add(asking.subtract(landing));
                        anyListedSpread = true;
                    }
                }
                openLines.add(line(row, asking, landing, asking, landing));
            }
            if (sold) {
                if (salePrice == null) {
                    soldMissingPrice++;
                } else {
                    soldRevenue = soldRevenue.add(salePrice);
                    anySoldRevenue = true;
                    soldPriced++;
                    if (landing != null) {
                        soldCost = soldCost.add(landing);
                        grossMargin = grossMargin.add(salePrice.subtract(landing));
                        marginCount++;
                    }
                }
                soldLines.add(line(row, salePrice, landing, salePrice, landing));
                String locationKey = locationKey(row.getSaleLocation());
                if (!locationKey.isEmpty()) {
                    soldByLocation.compute(locationKey, (k, current) -> current == null ? 1 : current + 1);
                    if (salePrice != null) {
                        soldValueByLocation.compute(locationKey, (k, soFar) -> soFar == null ? salePrice : soFar.add(salePrice));
                    }
                }
            }
        }

        for (ReportService.ReportRow row : report.getRows()) {
            if (ReportService.SOLD.equals(row.getSection())) {
                continue;
            }
            String addedOn = stockAddDate(arrivalByChassis.get(row.getChassisNo()), row.getListedOn());
            if (!inStockAddPeriod(addedOn, period)) {
                continue;
            }
            BigDecimal totalCost = VehicleTotalCost.of(
                    customsByChassis.get(row.getChassisNo()),
                    jobsByChassis.get(row.getChassisNo()),
                    extrasByChassis.get(row.getChassisNo())
            ).getTotal();
            if (totalCost != null) {
                stockCost = stockCost.add(totalCost);
                anyStockCost = true;
            }
        }

        int onHand = periodRows.size() - soldCount;

        openLines.sort((left, right) -> {
            int byDate = compareListed(right.getListedOn(), left.getListedOn());
            if (byDate != 0) {
                return byDate;
            }
            return left.getChassisNo().compareToIgnoreCase(right.getChassisNo());
        });
        Collections.sort(soldLines, new Comparator<SaleLine>() {
            @Override
            public int compare(SaleLine left, SaleLine right) {
                int byAmount = compareAmount(right.getSortAmount(), left.getSortAmount());
                if (byAmount != 0) {
                    return byAmount;
                }
                return left.getChassisNo().compareToIgnoreCase(right.getChassisNo());
            }
        });

        int openTotal = openLines.size();
        int soldTotal = soldLines.size();
        if (openLines.size() > TABLE_LIMIT) {
            openLines = new ArrayList<SaleLine>(openLines.subList(0, TABLE_LIMIT));
        }
        if (soldLines.size() > TABLE_LIMIT) {
            soldLines = new ArrayList<SaleLine>(soldLines.subList(0, TABLE_LIMIT));
        }

        int capacity = 0;
        int occupied = 0;
        int fullLocations = 0;
        int lowLocations = 0;
        List<LocationRow> locationRows = new ArrayList<LocationRow>();
        for (SaleLocation location : locations) {
            if (!location.isActive()) {
                continue;
            }
            capacity += Math.max(0, location.getCapacity());
            occupied += location.getOccupied();
            if (location.isFull()) {
                fullLocations++;
            } else if ("is-low".equals(location.getFillState())) {
                lowLocations++;
            }
            String key = locationKey(location.getLocation());
            Integer soldHere = soldByLocation.get(key);
            BigDecimal soldValue = soldValueByLocation.get(key);
            locationRows.add(new LocationRow(
                    location.getSaleCode(),
                    blank(location.getSaleName(), location.getSaleCode()),
                    blank(location.getLocation(), "—"),
                    "/ready-for-sale/" + location.getSaleCode(),
                    location.getOccupied(),
                    location.getCapacity(),
                    location.getRemaining(),
                    location.getFillPercent(),
                    location.getFillState(),
                    soldHere == null ? 0 : soldHere,
                    soldValue == null ? "—" : money(soldValue)
            ));
        }

        int soldForRate = soldCount;
        int saleReady = readyCount + listedCount + soldCount;
        String sellThrough = saleReady <= 0
                ? "—"
                : percent(soldForRate * 100.0 / saleReady);
        String averageSold = soldPriced <= 0
                ? "—"
                : money(soldRevenue.divide(BigDecimal.valueOf(soldPriced), 2, RoundingMode.HALF_UP));
        String marginPercent = marginCount <= 0 || soldRevenue.compareTo(BigDecimal.ZERO) == 0
                ? "—"
                : percent(grossMargin.multiply(BigDecimal.valueOf(100))
                        .divide(soldRevenue, 1, RoundingMode.HALF_UP).doubleValue());

        String periodName = periodLabel(period);
        String listedHint = anyListedAsking ? money(listedAsking) + " asking" : "No asking prices yet";
        String soldHint = soldTotal + (soldTotal == 1 ? " vehicle" : " vehicles");
        if (!"all".equals(period)) {
            listedHint = periodName + " · " + listedHint;
            soldHint = periodName + " · " + soldHint;
        }

        int periodTotal = periodRows.size();
        List<Map.Entry<String, Integer>> makeEntries = new ArrayList<Map.Entry<String, Integer>>(makeCounts.entrySet());
        Collections.sort(makeEntries, new Comparator<Map.Entry<String, Integer>>() {
            @Override
            public int compare(Map.Entry<String, Integer> left, Map.Entry<String, Integer> right) {
                int byCount = Integer.compare(right.getValue().intValue(), left.getValue().intValue());
                if (byCount != 0) {
                    return byCount;
                }
                return left.getKey().compareToIgnoreCase(right.getKey());
            }
        });
        int makeMax = 0;
        for (Map.Entry<String, Integer> make : makeEntries) {
            if (make.getValue().intValue() > makeMax) {
                makeMax = make.getValue().intValue();
            }
        }
        List<MakeBar> makes = new ArrayList<MakeBar>();
        int shownMakes = 0;
        for (Map.Entry<String, Integer> make : makeEntries) {
            if (shownMakes >= 8) {
                break;
            }
            int count = make.getValue().intValue();
            int width = makeMax <= 0 ? 0 : (int) Math.round(count * 100.0 / makeMax);
            int share = periodTotal <= 0 ? 0 : (int) Math.round(count * 100.0 / periodTotal);
            makes.add(new MakeBar(make.getKey(), count, width, share));
            shownMakes++;
        }

        List<StockRow> allStock = stockRows(periodRows, vehiclesByChassis);
        int stockTotal = allStock.size();
        int stockPages = stockPageCount(stockTotal);
        int stockPage = clampStockPage(rawPage, stockPages);
        List<StockRow> stock = stockPageSlice(allStock, stockPage);
        List<Integer> stockPageNumbers = stockPageNumbers(stockPage, stockPages);
        List<PlaceOption> places = placeOptions(locations);

        Set<String> availableChassis = availableChassis();
        int available = 0;
        for (ReportService.ReportRow row : periodRows) {
            if (row.getChassisNo() != null && availableChassis.contains(row.getChassisNo().trim())) {
                available++;
            }
        }
        String yardHint = "all".equals(period) ? "Every chassis on file" : periodName;
        String availableHint = "all".equals(period) ? "In the yard or on a sale floor" : periodName;
        String workshopHint = "all".equals(period) ? "Inspection, repairs, and yard" : periodName;
        String customsHint = "all".equals(period) ? "Clearance still open" : periodName;
        String importHint = "all".equals(period) ? "Still moving through import" : periodName;
        List<Metric> metrics = new ArrayList<Metric>();
        metrics.add(new Metric("Total vehicles", String.valueOf(periodTotal), yardHint, "/stock?period=" + period, "is-blue", "fa-car"));
        metrics.add(new Metric("Available", String.valueOf(available), availableHint, "/stock?period=" + period + "&scope=available", "is-green", "fa-circle-check"));
        metrics.add(new Metric("In workshop", String.valueOf(preparationCount), workshopHint, "/workshop-yard?status=open", "is-orange", "fa-wrench"));
        metrics.add(new Metric("Customs", String.valueOf(customsCount), customsHint, "/customs?status=open", "is-gold", "fa-file-invoice"));
        metrics.add(new Metric("Import", String.valueOf(importCount), importHint, "/import?status=open", "is-red", "fa-ship"));
        metrics.add(new Metric("Sold", String.valueOf(soldCount), soldHint, "/reports?section=sold", "is-slate", "fa-flag-checkered"));

        List<Stage> stages = new ArrayList<Stage>();
        stages.add(stage("Import", importCount, periodTotal, "/import", "rust"));
        stages.add(stage("Customs", customsCount, periodTotal, "/customs", "gold"));
        stages.add(stage("Preparation", preparationCount, periodTotal, "/workshop-yard", "sea"));
        stages.add(stage("Ready", readyCount, periodTotal, "/reports?section=ready", "sky"));
        stages.add(stage("Listed", listedCount, periodTotal, "/reports?section=listed", "violet"));
        stages.add(stage("Sold", soldCount, periodTotal, "/reports?section=sold", "leaf"));

        List<MoneyLine> moneyLines = new ArrayList<MoneyLine>();
        moneyLines.add(new MoneyLine("Stock at total cost", anyStockCost ? money(stockCost) : "—", ""));
        moneyLines.add(new MoneyLine("Listed asking", anyListedAsking ? money(listedAsking) : "—", ""));
        moneyLines.add(new MoneyLine(
                "Spread on priced listings",
                anyListedSpread ? money(listedSpread) : "—",
                tone(anyListedSpread ? listedSpread : null)
        ));
        moneyLines.add(new MoneyLine("Sold revenue", anySoldRevenue ? money(soldRevenue) : "—", "up"));
        moneyLines.add(new MoneyLine(
                "Landing cost of priced sales",
                marginCount == 0 ? "—" : money(soldCost),
                ""
        ));
        moneyLines.add(new MoneyLine(
                "Gross margin",
                marginCount == 0 ? "—" : money(grossMargin),
                tone(marginCount == 0 ? null : grossMargin)
        ));
        moneyLines.add(new MoneyLine("Sell-through", sellThrough, ""));
        moneyLines.add(new MoneyLine("Average sold price", averageSold, ""));

        List<ActionItem> actions = new ArrayList<ActionItem>();
        addTaxableActions(actions, report.getRows());
        addAction(actions, listedMissingPrice, "Listed without an asking price",
                "These vehicles are on a sale floor with no selling price.",
                "/reports?section=listed");
        addAction(actions, soldMissingPrice, "Sold without a price",
                "Mark the advertised or asking price so revenue is complete.",
                "/reports?section=sold");
        addAction(actions, readyCount, "Ready and not listed",
                "Preparation is finished. Move them onto a sale floor.",
                "/yards");
        addAction(actions, fullLocations, "Sale location is full",
                "No free spaces left.",
                "/ready-for-sale");
        addAction(actions, lowLocations, "Sale location is nearly full",
                "Three or fewer spaces left.",
                "/ready-for-sale");

        String summary = "all".equals(period)
                ? onHand + " on hand, "
                    + openTotal + " listed"
                    + (anyListedAsking ? " at " + money(listedAsking) : "")
                    + ", "
                    + soldTotal + " sold"
                    + (anySoldRevenue ? " for " + money(soldRevenue) : "")
                    + "."
                : periodName + " applies to every total, chart, and list. Unlisted stock stays on the board. "
                    + periodTotal + " vehicles, "
                    + openTotal + " listed"
                    + (anyListedAsking ? " at " + money(listedAsking) : "")
                    + ", "
                    + soldTotal + " sold"
                    + (anySoldRevenue ? " for " + money(soldRevenue) : "")
                    + ".";

        String chartJson = chartJson(stages, places, makes, stockCost, listedAsking, soldRevenue, grossMargin);
        String marginText = marginCount == 0 ? "—" : money(grossMargin);

        return new DashboardPage(
                summary,
                period,
                periodName,
                anyStockCost ? money(stockCost) : "—",
                sellThrough,
                averageSold,
                marginText,
                marginPercent,
                anyListedAsking ? money(listedAsking) : "—",
                anySoldRevenue ? money(soldRevenue) : "—",
                chartJson,
                metrics,
                stages,
                moneyLines,
                actions,
                locationRows,
                openLines,
                soldLines,
                openTotal,
                soldTotal,
                makes,
                stock,
                stockPage,
                stockPages,
                stockTotal,
                stockPageNumbers,
                places
        );
    }

    private Map<String, CustomsDocument> customsByChassis() {
        Map<String, CustomsDocument> documents = new HashMap<String, CustomsDocument>();
        for (CustomsDocument document : customsDocumentRepository.findAll()) {
            if (document.getChassisNo() != null) {
                documents.put(document.getChassisNo(), document);
            }
        }
        return documents;
    }

    private Map<String, String> arrivalByChassis() {
        Map<String, String> arrivedOn = new HashMap<String, String>();
        for (YardRecord yard : yardRecordRepository.findAll()) {
            if (yard.getChassisNo() != null) {
                arrivedOn.put(yard.getChassisNo(), yard.getArrivalDate());
            }
        }
        return arrivedOn;
    }

    private Map<String, WorkshopJob> jobsByChassis() {
        Map<String, WorkshopJob> jobs = new HashMap<String, WorkshopJob>();
        for (WorkshopJob job : workshopJobRepository.findAll()) {
            if (job.getChassisNo() != null) {
                jobs.put(job.getChassisNo(), job);
            }
        }
        return jobs;
    }

    private Map<String, BigDecimal> extrasByChassis() {
        Map<String, BigDecimal> extras = new HashMap<String, BigDecimal>();
        for (VehicleExtraCost extra : vehicleExtraCostRepository.findAll()) {
            if (extra.getChassisNo() == null) {
                continue;
            }
            BigDecimal amount = ReportService.parseMoney(extra.getAmount());
            if (amount == null) {
                continue;
            }
            String chassis = extra.getChassisNo().trim();
            BigDecimal soFar = extras.get(chassis);
            extras.put(chassis, soFar == null ? amount : soFar.add(amount));
        }
        return extras;
    }

    @Transactional(readOnly = true)
    public StockBoard stockBoard(String rawPeriod) {
        return stockBoard(rawPeriod, null);
    }

    @Transactional(readOnly = true)
    public StockBoard stockBoard(String rawPeriod, String scope) {
        String period = normalizePeriod(rawPeriod);
        ReportService.ReportPage report = reportService.build(null, ReportService.ALL);
        Map<String, Vehicle> vehicles = vehiclesByChassis();
        List<StockVehicle> rows = new ArrayList<StockVehicle>();
        for (ReportService.ReportRow row : report.getRows()) {
            if (!inDashboardPeriod(row.getListedOn(), period)) {
                continue;
            }
            Vehicle vehicle = vehicles.get(row.getChassisNo());
            if (vehicle == null) {
                continue;
            }
            rows.add(new StockVehicle(
                    vehicle,
                    row.getSection(),
                    statusLabel(row.getSection()),
                    statusTone(row.getSection()),
                    row.getViewPath()
            ));
        }
        Collections.sort(rows, new Comparator<StockVehicle>() {
            @Override
            public int compare(StockVehicle left, StockVehicle right) {
                int byStock = stockSortKey(left.getVehicle()).compareToIgnoreCase(stockSortKey(right.getVehicle()));
                if (byStock != 0) {
                    return byStock;
                }
                return chassisSortKey(left.getVehicle()).compareToIgnoreCase(chassisSortKey(right.getVehicle()));
            }
        });
        String stage = stageScope(scope);
        if (stage != null) {
            List<StockVehicle> kept = new ArrayList<StockVehicle>();
            for (StockVehicle row : rows) {
                if (stage.equals(row.getSection())) {
                    kept.add(row);
                }
            }
            rows = kept;
        } else if ("available".equals(normalizeScope(scope))) {
            Set<String> available = availableChassis();
            List<StockVehicle> kept = new ArrayList<StockVehicle>();
            for (StockVehicle row : rows) {
                String chassis = row.getVehicle().getChassisNo();
                if (chassis != null && available.contains(chassis.trim())) {
                    kept.add(row);
                }
            }
            rows = kept;
        }
        return new StockBoard(period, periodLabel(period), rows);
    }

    private Set<String> availableChassis() {
        Map<String, SaleListing> listings = new HashMap<String, SaleListing>();
        for (SaleListing listing : saleListingRepository.findAll()) {
            if (listing.getChassisNo() != null && !listing.getChassisNo().trim().isEmpty()) {
                listings.put(listing.getChassisNo().trim(), listing);
            }
        }
        Set<String> chassis = new LinkedHashSet<String>();
        for (SaleListing listing : listings.values()) {
            if (onSale(listing)) {
                chassis.add(listing.getChassisNo().trim());
            }
        }
        for (YardRecord record : yardRecordRepository.findAll()) {
            if (record.getChassisNo() == null || record.getChassisNo().trim().isEmpty()) {
                continue;
            }
            String key = record.getChassisNo().trim();
            SaleListing listing = listings.get(key);
            if (listing != null && listing.isSold()) {
                continue;
            }
            if (onSale(listing)) {
                continue;
            }
            if (filled(record.getBayNo())) {
                chassis.add(key);
            }
        }
        return chassis;
    }

    private static boolean onSale(SaleListing listing) {
        if (listing == null || listing.isSold()) {
            return false;
        }
        return listing.isListed() || filled(listing.getSaleCode()) || filled(listing.getSaleLocation());
    }

    private static boolean filled(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static String normalizeScope(String scope) {
        return scope == null ? "" : scope.trim().toLowerCase(Locale.ROOT);
    }

    private static String stageScope(String scope) {
        String value = normalizeScope(scope);
        if (ReportService.IMPORT.equals(value)
                || ReportService.CUSTOMS.equals(value)
                || ReportService.PREPARATION.equals(value)) {
            return value;
        }
        return null;
    }

    private static String stockSortKey(Vehicle vehicle) {
        String stockNo = vehicle.getStockNo();
        if (stockNo == null || stockNo.trim().isEmpty()) {
            return "\uffff";
        }
        return stockNo.trim();
    }

    private static String chassisSortKey(Vehicle vehicle) {
        String chassis = vehicle.getChassisNo();
        return chassis == null ? "" : chassis.trim();
    }

    private static String statusLabel(String section) {
        if (ReportService.CUSTOMS.equals(section)) {
            return "Customs";
        }
        if (ReportService.PREPARATION.equals(section)) {
            return "Preparation";
        }
        if (ReportService.READY.equals(section)) {
            return "Ready";
        }
        if (ReportService.LISTED.equals(section)) {
            return "Listed";
        }
        if (ReportService.SOLD.equals(section)) {
            return "Sold";
        }
        return "Import";
    }

    private static String statusTone(String section) {
        if (ReportService.CUSTOMS.equals(section)) {
            return "gold";
        }
        if (ReportService.PREPARATION.equals(section)) {
            return "sea";
        }
        if (ReportService.READY.equals(section)) {
            return "sky";
        }
        if (ReportService.LISTED.equals(section)) {
            return "violet";
        }
        if (ReportService.SOLD.equals(section)) {
            return "leaf";
        }
        return "rust";
    }

    private Map<String, Vehicle> vehiclesByChassis() {
        Map<String, Vehicle> vehicles = new HashMap<String, Vehicle>();
        for (Vehicle vehicle : vehicleService.findAll()) {
            if (vehicle.getChassisNo() != null) {
                vehicles.put(vehicle.getChassisNo(), vehicle);
            }
        }
        return vehicles;
    }

    private List<StockRow> stockRows(
            List<ReportService.ReportRow> rows,
            Map<String, Vehicle> vehicles
    ) {
        List<StockRow> stock = new ArrayList<StockRow>();
        for (ReportService.ReportRow row : rows) {
            if (ReportService.SOLD.equals(row.getSection())) {
                continue;
            }
            Vehicle vehicle = vehicles.get(row.getChassisNo());
            PipelineResumeService.Resume resume = pipelineResumeService.resumeFor(vehicle);
            if (resume == null) {
                continue;
            }
            String id = blank(vehicle.getStockNo(), row.getChassisNo());
            stock.add(new StockRow(
                    id,
                    row.getChassisNo(),
                    makeAndModel(vehicle, row.getVehicleLabel()),
                    blank(vehicle.getYearValue(), blank(row.getYear(), "—")),
                    blank(vehicle.getMileage(), "—"),
                    resume.getHref(),
                    resume.getLabel()
            ));
        }
        Collections.sort(stock, new Comparator<StockRow>() {
            @Override
            public int compare(StockRow left, StockRow right) {
                int byNo = Integer.compare(
                        VehicleService.parseVehicleNoSuffix(right.getIdLabel()),
                        VehicleService.parseVehicleNoSuffix(left.getIdLabel()));
                if (byNo != 0) {
                    return byNo;
                }
                return right.getChassisNo().compareToIgnoreCase(left.getChassisNo());
            }
        });
        return stock;
    }

    private static String makeAndModel(Vehicle vehicle, String fallback) {
        String make = vehicle.getMake() == null ? "" : vehicle.getMake().trim();
        String model = vehicle.getModel() == null ? "" : vehicle.getModel().trim();
        if (!make.isEmpty() && !model.isEmpty()) {
            if (model.toLowerCase(Locale.ROOT).startsWith(make.toLowerCase(Locale.ROOT))) {
                return model;
            }
            return make + " " + model;
        }
        if (!model.isEmpty()) {
            return model;
        }
        if (!make.isEmpty()) {
            return make;
        }
        return blank(fallback, "—");
    }

    static int stockPageCount(int total) {
        if (total <= 0) {
            return 0;
        }
        return (total + STOCK_PAGE_SIZE - 1) / STOCK_PAGE_SIZE;
    }

    static int clampStockPage(int page, int pages) {
        if (pages <= 0) {
            return 1;
        }
        if (page < 1) {
            return 1;
        }
        if (page > pages) {
            return pages;
        }
        return page;
    }

    static <T> List<T> stockPageSlice(List<T> rows, int page) {
        int total = rows.size();
        if (total == 0) {
            return rows;
        }
        int safePage = clampStockPage(page, stockPageCount(total));
        int from = (safePage - 1) * STOCK_PAGE_SIZE;
        int to = Math.min(from + STOCK_PAGE_SIZE, total);
        return new ArrayList<T>(rows.subList(from, to));
    }

    static List<Integer> stockPageNumbers(int page, int pages) {
        List<Integer> numbers = new ArrayList<>();
        if (pages <= 1) {
            return numbers;
        }
        if (pages <= 7) {
            for (int number = 1; number <= pages; number++) {
                numbers.add(number);
            }
            return numbers;
        }
        numbers.add(1);
        int start = Math.max(2, page - 1);
        int end = Math.min(pages - 1, page + 1);
        if (page <= 3) {
            start = 2;
            end = 4;
        } else if (page >= pages - 2) {
            start = pages - 3;
            end = pages - 1;
        }
        if (start > 2) {
            numbers.add(0);
        }
        for (int number = start; number <= end; number++) {
            numbers.add(number);
        }
        if (end < pages - 1) {
            numbers.add(0);
        }
        numbers.add(pages);
        return numbers;
    }

    private List<PlaceOption> placeOptions(List<SaleLocation> locations) {
        List<PlaceOption> places = new ArrayList<>();
        for (SaleLocation location : locations) {
            if (!location.isActive()) {
                continue;
            }
            places.add(new PlaceOption(
                    "sale",
                    location.getId(),
                    location.getSaleCode(),
                    blank(location.getSaleName(), location.getSaleCode()),
                    blank(location.getLocation(), ""),
                    "/ready-for-sale/" + location.getSaleCode(),
                    location.getLatitude(),
                    location.getLongitude(),
                    location.getOccupied(),
                    location.getCapacity()
            ));
        }
        for (YardBay bay : yardBayService.listActive()) {
            places.add(new PlaceOption(
                    "yard",
                    bay.getId(),
                    bay.getBayCode(),
                    blank(bay.getYardName(), bay.getBayCode()),
                    blank(bay.getLocation(), ""),
                    "/yards/" + bay.getBayCode(),
                    bay.getLatitude(),
                    bay.getLongitude(),
                    bay.getOccupied(),
                    bay.getCapacity()
            ));
        }
        return places;
    }

    private static boolean inDashboardPeriod(String listedOn, String period) {
        if ("all".equals(period)) {
            return true;
        }
        if (listedOn == null || listedOn.trim().isEmpty() || "—".equals(listedOn.trim())) {
            return true;
        }
        return !Period.matchesPeriod(listedOn, period);
    }

    /**
     * Date the vehicle entered stock: the yard arrival date, or the sale date when it never went to a yard.
     */
    static String stockAddDate(String arrivalDate, String listedOn) {
        String arrival = normalizeStockDate(arrivalDate);
        if (arrival != null) {
            return arrival;
        }
        return normalizeStockDate(listedOn);
    }

    static boolean inStockAddPeriod(String stockAddDate, String period) {
        if ("all".equals(period)) {
            return true;
        }
        if (stockAddDate == null || stockAddDate.trim().isEmpty()) {
            return false;
        }
        return !Period.matchesPeriod(stockAddDate, period);
    }

    private static String normalizeStockDate(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        if (text.isEmpty() || "—".equals(text) || "-".equals(text)) {
            return null;
        }
        String iso = SaleListing.toIsoDate(text);
        return iso != null ? iso : text;
    }

    private static String normalizePeriod(String period) {
        if (period == null) {
            return "all";
        }
        String value = period.trim().toLowerCase(Locale.ROOT);
        if ("today".equals(value) || "week".equals(value) || "month".equals(value)
                || "quarter".equals(value) || "year".equals(value)) {
            return value;
        }
        return "all";
    }

    private static String periodLabel(String period) {
        if ("today".equals(period)) {
            return "Today";
        }
        if ("week".equals(period)) {
            return "This week";
        }
        if ("month".equals(period)) {
            return "This month";
        }
        if ("quarter".equals(period)) {
            return "This quarter";
        }
        if ("year".equals(period)) {
            return "This year";
        }
        return "All time";
    }

    private static String chartJson(
            List<Stage> stages,
            List<PlaceOption> places,
            List<MakeBar> makes,
            BigDecimal stockCost,
            BigDecimal listedAsking,
            BigDecimal soldRevenue,
            BigDecimal grossMargin
    ) {
        Map<String, Object> root = new HashMap<>();
        List<String> stageLabels = new ArrayList<>();
        List<Integer> stageValues = new ArrayList<>();
        for (Stage stage : stages) {
            stageLabels.add(stage.getLabel());
            stageValues.add(stage.getCount());
        }
        Map<String, Object> stageChart = new HashMap<>();
        stageChart.put("labels", stageLabels);
        stageChart.put("values", stageValues);
        root.put("stages", stageChart);

        Map<String, Object> moneyChart = new HashMap<>();
        List<String> moneyLabels = new ArrayList<>();
        moneyLabels.add("Stock cost");
        moneyLabels.add("Listed asking");
        moneyLabels.add("Sold revenue");
        moneyLabels.add("Gross margin");
        List<Double> moneyValues = new ArrayList<>();
        moneyValues.add(stockCost.doubleValue());
        moneyValues.add(listedAsking.doubleValue());
        moneyValues.add(soldRevenue.doubleValue());
        moneyValues.add(grossMargin.doubleValue());
        moneyChart.put("labels", moneyLabels);
        moneyChart.put("values", moneyValues);
        root.put("money", moneyChart);

        List<String> makeLabels = new ArrayList<>();
        List<Integer> makeValues = new ArrayList<>();
        for (MakeBar make : makes) {
            makeLabels.add(make.getMake());
            makeValues.add(make.getCount());
        }
        Map<String, Object> makeChart = new HashMap<>();
        makeChart.put("labels", makeLabels);
        makeChart.put("values", makeValues);
        root.put("makes", makeChart);

        List<Map<String, Object>> pins = new ArrayList<>();
        for (PlaceOption place : places) {
            if (place.getLatitude() == null || place.getLongitude() == null) {
                continue;
            }
            Map<String, Object> pin = new HashMap<>();
            pin.put("kind", place.getKind());
            pin.put("name", place.getName());
            pin.put("code", place.getCode());
            pin.put("detail", place.getDetail());
            pin.put("lat", place.getLatitude());
            pin.put("lng", place.getLongitude());
            pin.put("occupied", place.getOccupied());
            pin.put("capacity", place.getCapacity());
            pins.add(pin);
        }
        root.put("places", pins);

        try {
            return new ObjectMapper().writeValueAsString(root);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private static SaleLine line(
            ReportService.ReportRow row,
            BigDecimal price,
            BigDecimal landing,
            BigDecimal left,
            BigDecimal right
    ) {
        BigDecimal spread = left != null && right != null ? left.subtract(right) : null;
        return new SaleLine(
                row.getChassisNo(),
                row.getVehicleLabel(),
                row.getYear(),
                row.getSaleLocation(),
                row.getListedOn(),
                row.getViewPath(),
                price == null ? "—" : money(price),
                landing == null ? "—" : money(landing),
                spread == null ? "—" : money(spread),
                tone(spread),
                price
        );
    }

    private static Stage stage(String label, int count, int total, String href, String tone) {
        int width = total <= 0 || count <= 0 ? 0 : (int) Math.round(count * 100.0 / total);
        if (count > 0 && width < 4) {
            width = 4;
        }
        return new Stage(label, count, width, href, tone);
    }

    public List<ActionItem> attention() {
        ReportService.ReportPage report = reportService.build(null, ReportService.ALL);
        int listedMissingPrice = 0;
        int soldMissingPrice = 0;
        int readyCount = 0;
        for (ReportService.ReportRow row : report.getRows()) {
            boolean sold = ReportService.SOLD.equals(row.getSection());
            boolean listed = ReportService.LISTED.equals(row.getSection());
            if (ReportService.READY.equals(row.getSection())) {
                readyCount++;
            }
            if (listed && row.getAskingAmount() == null) {
                listedMissingPrice++;
            }
            if (sold) {
                BigDecimal advertised = row.getAdvertisedAmount();
                BigDecimal asking = row.getAskingAmount();
                if ((advertised != null ? advertised : asking) == null) {
                    soldMissingPrice++;
                }
            }
        }
        int fullLocations = 0;
        int lowLocations = 0;
        for (SaleLocation location : saleLocationService.listAll()) {
            if (!location.isActive()) {
                continue;
            }
            if (location.isFull()) {
                fullLocations++;
            } else if ("is-low".equals(location.getFillState())) {
                lowLocations++;
            }
        }
        List<ActionItem> actions = new ArrayList<ActionItem>();
        addTaxableActions(actions, report.getRows());
        addAction(actions, listedMissingPrice, "Listed without an asking price",
                "These vehicles are on a sale floor with no selling price.",
                "/reports?section=listed");
        addAction(actions, soldMissingPrice, "Sold without a price",
                "Mark the advertised or asking price so revenue is complete.",
                "/reports?section=sold");
        addAction(actions, readyCount, "Ready and not listed",
                "Preparation is finished. Move them onto a sale floor.",
                "/yards");
        addAction(actions, fullLocations, "Sale location is full",
                "No free spaces left.",
                "/ready-for-sale");
        addAction(actions, lowLocations, "Sale location is nearly full",
                "Three or fewer spaces left.",
                "/ready-for-sale");
        return actions;
    }

    private static void addAction(List<ActionItem> actions, int count, String title, String detail, String href) {
        if (count <= 0) {
            return;
        }
        String phrase = count == 1 ? title : title.replace("location is", "locations are").replace("vehicle", "vehicles");
        if (count == 1 && title.startsWith("Listed")) {
            phrase = "1 vehicle is listed without an asking price";
        } else if (count > 1 && title.startsWith("Listed")) {
            phrase = count + " vehicles are listed without an asking price";
        } else if (title.startsWith("Sold")) {
            phrase = count + (count == 1 ? " sale has no price" : " sales have no price");
        } else if (title.startsWith("Ready")) {
            phrase = count + (count == 1 ? " vehicle is ready and not listed" : " vehicles are ready and not listed");
        } else if (title.startsWith("Sale") && title.contains("full") && !title.contains("nearly")) {
            phrase = count + (count == 1 ? " sale location is full" : " sale locations are full");
        } else if (title.contains("nearly")) {
            phrase = count + (count == 1 ? " sale location is nearly full" : " sale locations are nearly full");
        }
        actions.add(new ActionItem(phrase, detail, href, ""));
    }

    private void addTaxableActions(List<ActionItem> actions, List<ReportService.ReportRow> rows) {
        Map<String, String> listedOn = new HashMap<>();
        for (SaleListing listing : saleListingRepository.findAll()) {
            if (listing.getChassisNo() != null) {
                listedOn.put(listing.getChassisNo(), listing.getListedOn());
            }
        }
        Map<String, String> arrivedOn = new HashMap<>();
        for (YardRecord yard : yardRecordRepository.findAll()) {
            if (yard.getChassisNo() != null) {
                arrivedOn.put(yard.getChassisNo(), yard.getArrivalDate());
            }
        }
        List<AttentionVehicle> comingSoon = new ArrayList<AttentionVehicle>();
        List<AttentionVehicle> started = new ArrayList<AttentionVehicle>();
        for (ReportService.ReportRow row : rows) {
            if (ReportService.SOLD.equals(row.getSection())) {
                continue;
            }
            Integer days = StandardReportService.daysInStock(
                    listedOn.get(row.getChassisNo()),
                    arrivedOn.get(row.getChassisNo())
            );
            if (days == null || row.getChassisNo() == null || row.getChassisNo().trim().isEmpty()) {
                continue;
            }
            if (days > 90) {
                started.add(attentionVehicle(row, days.intValue()));
            } else if (days > 60) {
                comingSoon.add(attentionVehicle(row, days.intValue()));
            }
        }
        sortByDays(started);
        sortByDays(comingSoon);
        if (!started.isEmpty()) {
            int count = started.size();
            actions.add(new ActionItem(
                    count + (count == 1
                            ? " vehicle — taxable period has started"
                            : " vehicles — taxable period has started"),
                    "In stock more than 90 days. The taxable period has started.",
                    "/reports/stock",
                    "is-due",
                    started
            ));
        }
        if (!comingSoon.isEmpty()) {
            int count = comingSoon.size();
            actions.add(new ActionItem(
                    count + (count == 1
                            ? " vehicle — taxable period is coming soon"
                            : " vehicles — taxable period is coming soon"),
                    "In stock more than 60 days. Sell before the taxable period starts.",
                    "/reports/stock",
                    "is-soon",
                    comingSoon
            ));
        }
    }

    private static AttentionVehicle attentionVehicle(ReportService.ReportRow row, int days) {
        String chassis = row.getChassisNo().trim();
        return new AttentionVehicle(
                vehicleTitle(row.getVehicleLabel(), row.getYear()),
                days + " days in stock",
                chassis,
                "/vehicle/" + UriUtils.encodePathSegment(chassis, StandardCharsets.UTF_8),
                days
        );
    }

    private static String vehicleTitle(String label, String year) {
        String name = label == null ? "" : label.trim();
        if (name.isEmpty() || "—".equals(name) || "-".equals(name)) {
            name = "";
        } else {
            name = tidyRepeatedMake(name);
        }
        String when = year == null ? "" : year.trim();
        if (when.isEmpty() || "—".equals(when) || "-".equals(when)) {
            when = "";
        }
        if (!name.isEmpty() && !when.isEmpty()) {
            return name + " · " + when;
        }
        if (!name.isEmpty()) {
            return name;
        }
        if (!when.isEmpty()) {
            return when;
        }
        return "Vehicle";
    }

    private static String tidyRepeatedMake(String name) {
        String[] parts = name.split("\\s+");
        if (parts.length < 2 || !parts[0].equalsIgnoreCase(parts[1])) {
            return name;
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 1; i < parts.length; i++) {
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(parts[i]);
        }
        return builder.toString();
    }

    private static void sortByDays(List<AttentionVehicle> vehicles) {
        Collections.sort(vehicles, new Comparator<AttentionVehicle>() {
            @Override
            public int compare(AttentionVehicle left, AttentionVehicle right) {
                return Integer.compare(right.getDays(), left.getDays());
            }
        });
    }

    private static int compareListed(String left, String right) {
        boolean leftBlank = isBlankDate(left);
        boolean rightBlank = isBlankDate(right);
        if (leftBlank && rightBlank) {
            return 0;
        }
        if (leftBlank) {
            return 1;
        }
        if (rightBlank) {
            return -1;
        }
        return left.compareTo(right);
    }

    private static int compareAmount(BigDecimal left, BigDecimal right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return -1;
        }
        if (right == null) {
            return 1;
        }
        return left.compareTo(right);
    }

    private static boolean isBlankDate(String value) {
        return value == null || value.trim().isEmpty() || "—".equals(value.trim());
    }

    private static String locationKey(String location) {
        if (location == null) {
            return "";
        }
        String text = location.trim();
        if (text.isEmpty() || "—".equals(text) || "-".equals(text)) {
            return "";
        }
        return text.toLowerCase(Locale.ROOT);
    }

    private static String blank(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return value.trim();
    }

    private static String tone(BigDecimal value) {
        if (value == null || value.signum() == 0) {
            return "";
        }
        return value.signum() > 0 ? "up" : "down";
    }

    private static String money(BigDecimal value) {
        DecimalFormat format = new DecimalFormat("#,##0.##");
        return "Rs. " + format.format(value);
    }

    private static String percent(double value) {
        DecimalFormat format = new DecimalFormat("0.#");
        return format.format(value) + "%";
    }

    @Getter
    public static final class DashboardPage {
        private final String summary;
        private final String period;
        private final String periodLabel;
        private final String stockCost;
        private final String sellThrough;
        private final String averageSold;
        private final String grossMargin;
        private final String marginPercent;
        private final String listedAsking;
        private final String soldRevenue;
        private final String chartJson;
        private final List<Metric> metrics;
        private final List<Stage> stages;
        private final List<MoneyLine> moneyLines;
        private final List<ActionItem> actions;
        private final List<LocationRow> locations;
        private final List<SaleLine> listings;
        private final List<SaleLine> soldVehicles;
        private final int openTotal;
        private final int soldTotal;
        private final List<MakeBar> makes;
        private final List<StockRow> stock;
        private final int stockPage;
        private final int stockPages;
        private final int stockTotal;
        private final List<Integer> stockPageNumbers;
        private final List<PlaceOption> places;

        public DashboardPage(
                String summary,
                String period,
                String periodLabel,
                String stockCost,
                String sellThrough,
                String averageSold,
                String grossMargin,
                String marginPercent,
                String listedAsking,
                String soldRevenue,
                String chartJson,
                List<Metric> metrics,
                List<Stage> stages,
                List<MoneyLine> moneyLines,
                List<ActionItem> actions,
                List<LocationRow> locations,
                List<SaleLine> listings,
                List<SaleLine> soldVehicles,
                int openTotal,
                int soldTotal,
                List<MakeBar> makes,
                List<StockRow> stock,
                int stockPage,
                int stockPages,
                int stockTotal,
                List<Integer> stockPageNumbers,
                List<PlaceOption> places
        ) {
            this.summary = summary;
            this.period = period;
            this.periodLabel = periodLabel;
            this.stockCost = stockCost;
            this.sellThrough = sellThrough;
            this.averageSold = averageSold;
            this.grossMargin = grossMargin;
            this.marginPercent = marginPercent;
            this.listedAsking = listedAsking;
            this.soldRevenue = soldRevenue;
            this.chartJson = chartJson;
            this.metrics = metrics;
            this.stages = stages;
            this.moneyLines = moneyLines;
            this.actions = actions;
            this.locations = locations;
            this.listings = listings;
            this.soldVehicles = soldVehicles;
            this.openTotal = openTotal;
            this.soldTotal = soldTotal;
            this.makes = makes;
            this.stock = stock;
            this.stockPage = stockPage;
            this.stockPages = stockPages;
            this.stockTotal = stockTotal;
            this.stockPageNumbers = stockPageNumbers;
            this.places = places;
        }

        public int getStockPageSize() { return STOCK_PAGE_SIZE; }

        public String getStockRange() {
            if (stock.isEmpty() || stockTotal <= 0) {
                return "";
            }
            int from = (stockPage - 1) * STOCK_PAGE_SIZE + 1;
            int to = from + stock.size() - 1;
            return from + "–" + to + " of " + stockTotal;
        }

    }

    public static final class Metric {
        private final String label;
        private final String value;
        private final String hint;
        private final String href;
        private final String tone;
        private final String icon;

        public Metric(String label, String value, String hint, String href, String tone, String icon) {
            this.label = label;
            this.value = value;
            this.hint = hint;
            this.href = href;
            this.tone = tone;
            this.icon = icon;
        }

        public String getLabel() { return label; }
        public String getValue() { return value; }
        public String getHint() { return hint; }
        public String getHref() { return href; }
        public String getTone() { return tone; }
        public String getIcon() { return icon; }
    }

    public static final class Stage {
        private final String label;
        private final int count;
        private final int width;
        private final String href;
        private final String tone;

        public Stage(String label, int count, int width, String href, String tone) {
            this.label = label;
            this.count = count;
            this.width = width;
            this.href = href;
            this.tone = tone;
        }

        public String getLabel() { return label; }
        public int getCount() { return count; }
        public int getWidth() { return width; }
        public String getHref() { return href; }
        public String getTone() { return tone; }
    }

    public static final class MoneyLine {
        private final String label;
        private final String value;
        private final String tone;

        public MoneyLine(String label, String value, String tone) {
            this.label = label;
            this.value = value;
            this.tone = tone;
        }

        public String getLabel() { return label; }
        public String getValue() { return value; }
        public String getTone() { return tone; }
    }

    public static final class ActionItem {
        private final String title;
        private final String detail;
        private final String href;
        private final String tone;
        private final List<AttentionVehicle> vehicles;

        public ActionItem(String title, String detail, String href, String tone) {
            this(title, detail, href, tone, Collections.<AttentionVehicle>emptyList());
        }

        public ActionItem(String title, String detail, String href, String tone, List<AttentionVehicle> vehicles) {
            this.title = title;
            this.detail = detail;
            this.href = href;
            this.tone = tone == null ? "" : tone;
            this.vehicles = vehicles == null
                    ? Collections.<AttentionVehicle>emptyList()
                    : vehicles;
        }

        public String getTitle() { return title; }
        public String getDetail() { return detail; }
        public String getHref() { return href; }
        public String getTone() { return tone; }
        public List<AttentionVehicle> getVehicles() { return vehicles; }
        public boolean isHasVehicles() { return !vehicles.isEmpty(); }
    }

    public static final class AttentionVehicle {
        private final String label;
        private final String detail;
        private final String chassisNo;
        private final String href;
        private final int days;

        public AttentionVehicle(String label, String detail, String chassisNo, String href, int days) {
            this.label = label;
            this.detail = detail;
            this.chassisNo = chassisNo;
            this.href = href;
            this.days = days;
        }

        public String getLabel() { return label; }
        public String getDetail() { return detail; }
        public String getChassisNo() { return chassisNo; }
        public String getHref() { return href; }
        public int getDays() { return days; }
    }

    public static final class LocationRow {
        private final String code;
        private final String name;
        private final String location;
        private final String href;
        private final int occupied;
        private final int capacity;
        private final int remaining;
        private final int fill;
        private final String state;
        private final int soldCount;
        private final String soldValue;

        public LocationRow(
                String code,
                String name,
                String location,
                String href,
                int occupied,
                int capacity,
                int remaining,
                int fill,
                String state,
                int soldCount,
                String soldValue
        ) {
            this.code = code;
            this.name = name;
            this.location = location;
            this.href = href;
            this.occupied = occupied;
            this.capacity = capacity;
            this.remaining = remaining;
            this.fill = fill;
            this.state = state;
            this.soldCount = soldCount;
            this.soldValue = soldValue;
        }

        public String getCode() { return code; }
        public String getName() { return name; }
        public String getLocation() { return location; }
        public String getHref() { return href; }
        public int getOccupied() { return occupied; }
        public int getCapacity() { return capacity; }
        public int getRemaining() { return remaining; }
        public int getFill() { return fill; }
        public String getState() { return state; }
        public int getSoldCount() { return soldCount; }
        public String getSoldValue() { return soldValue; }
    }

    public static final class SaleLine {
        private final String chassisNo;
        private final String vehicleLabel;
        private final String year;
        private final String location;
        private final String listedOn;
        private final String viewPath;
        private final String price;
        private final String landing;
        private final String spread;
        private final String spreadTone;
        private final BigDecimal sortAmount;

        public SaleLine(
                String chassisNo,
                String vehicleLabel,
                String year,
                String location,
                String listedOn,
                String viewPath,
                String price,
                String landing,
                String spread,
                String spreadTone,
                BigDecimal sortAmount
        ) {
            this.chassisNo = chassisNo;
            this.vehicleLabel = vehicleLabel;
            this.year = year;
            this.location = location;
            this.listedOn = listedOn;
            this.viewPath = viewPath;
            this.price = price;
            this.landing = landing;
            this.spread = spread;
            this.spreadTone = spreadTone;
            this.sortAmount = sortAmount;
        }

        public String getChassisNo() { return chassisNo; }
        public String getVehicleLabel() { return vehicleLabel; }
        public String getYear() { return year; }
        public String getLocation() { return location; }
        public String getListedOn() { return listedOn; }
        public String getViewPath() { return viewPath; }
        public String getPrice() { return price; }
        public String getLanding() { return landing; }
        public String getSpread() { return spread; }
        public String getSpreadTone() { return spreadTone; }
        public BigDecimal getSortAmount() { return sortAmount; }
    }

    public static final class MakeBar {
        private final String make;
        private final int count;
        private final int width;
        private final int share;

        public MakeBar(String make, int count, int width, int share) {
            this.make = make;
            this.count = count;
            this.width = width;
            this.share = share;
        }

        public String getMake() { return make; }
        public int getCount() { return count; }
        public int getWidth() { return width; }
        public int getShare() { return share; }
    }

    public static final class StockRow {
        private final String idLabel;
        private final String chassisNo;
        private final String makeModel;
        private final String year;
        private final String mileage;
        private final String actionHref;
        private final String actionLabel;

        public StockRow(
                String idLabel,
                String chassisNo,
                String makeModel,
                String year,
                String mileage,
                String actionHref,
                String actionLabel
        ) {
            this.idLabel = idLabel;
            this.chassisNo = chassisNo;
            this.makeModel = makeModel;
            this.year = year;
            this.mileage = mileage;
            this.actionHref = actionHref;
            this.actionLabel = actionLabel;
        }

        public String getIdLabel() { return idLabel; }
        public String getChassisNo() { return chassisNo; }
        public String getMakeModel() { return makeModel; }
        public String getYear() { return year; }
        public String getMileage() { return mileage; }
        public String getActionHref() { return actionHref; }
        public String getActionLabel() { return actionLabel; }
    }

    public static final class PlaceOption {
        private final String kind;
        private final Long id;
        private final String code;
        private final String name;
        private final String detail;
        private final String href;
        private final Double latitude;
        private final Double longitude;
        private final int occupied;
        private final int capacity;

        public PlaceOption(
                String kind,
                Long id,
                String code,
                String name,
                String detail,
                String href,
                Double latitude,
                Double longitude,
                int occupied,
                int capacity
        ) {
            this.kind = kind;
            this.id = id;
            this.code = code;
            this.name = name;
            this.detail = detail;
            this.href = href;
            this.latitude = latitude;
            this.longitude = longitude;
            this.occupied = occupied;
            this.capacity = capacity;
        }

        public String getKind() { return kind; }
        public Long getId() { return id; }
        public String getCode() { return code; }
        public String getName() { return name; }
        public String getDetail() { return detail; }
        public String getHref() { return href; }
        public Double getLatitude() { return latitude; }
        public Double getLongitude() { return longitude; }
        public int getOccupied() { return occupied; }
        public int getCapacity() { return capacity; }
        public boolean isPinned() { return latitude != null && longitude != null; }
    }

    @Getter
    public static final class StockBoard {
        private final String period;
        private final String periodLabel;
        private final List<StockVehicle> rows;

        public StockBoard(String period, String periodLabel, List<StockVehicle> rows) {
            this.period = period;
            this.periodLabel = periodLabel;
            this.rows = rows;
        }
    }

    @Getter
    public static final class StockVehicle {
        private final Vehicle vehicle;
        private final String section;
        private final String statusLabel;
        private final String statusTone;
        private final String viewPath;

        public StockVehicle(Vehicle vehicle, String section, String statusLabel, String statusTone, String viewPath) {
            this.vehicle = vehicle;
            this.section = section;
            this.statusLabel = statusLabel;
            this.statusTone = statusTone;
            this.viewPath = viewPath;
        }
    }
}
