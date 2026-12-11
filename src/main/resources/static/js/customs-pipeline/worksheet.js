(function () {
    var AMOUNT_IDS = [
        "worksheetWebsiteValue",
        "worksheetLocalTaxes",
        "worksheetFifteenPercent",
        "worksheetFobValue85",
        "worksheetLcAmount",
        "worksheetFiscalFob",
        "worksheetFiscalFreight",
        "worksheetFiscalInsurance",
        "worksheetFiscalOptions",
        "worksheetFiscalTotal"
    ];

    function parseNumber(value) {
        if (value == null) {
            return null;
        }
        var cleaned = String(value).replace(/,/g, "").replace(/[^\d.-]/g, "").trim();
        if (!cleaned) {
            return null;
        }
        var num = Number(cleaned);
        return isFinite(num) ? num : null;
    }

    function formatAmount(value) {
        if (value == null || !isFinite(value)) {
            return "";
        }
        var fixed = value.toFixed(2);
        var parts = fixed.split(".");
        parts[0] = parts[0].replace(/\B(?=(\d{3})+(?!\d))/g, ",");
        return parts.join(".");
    }

    function formatField(id) {
        var el = document.getElementById(id);
        if (!el || !el.value || !el.value.trim()) {
            return;
        }
        var num = parseNumber(el.value);
        if (num != null) {
            el.value = formatAmount(num);
        }
    }

    function formatAllAmountFields() {
        AMOUNT_IDS.forEach(formatField);
    }

    function bindAmountFormatting() {
        AMOUNT_IDS.forEach(function (id) {
            var el = document.getElementById(id);
            if (!el) {
                return;
            }
            el.addEventListener("blur", function () {
                formatField(id);
            });
        });
        formatAllAmountFields();
    }

    ClearanceStage({
        title: "Working sheet",
        uploadUrl: "/worksheet/upload-document",
        parseUrl: "/worksheet/parse-document",
        docUrlPrefix: "/worksheet/documents/",
        originalNameId: "page4OriginalName",
        storedNameId: "page4StoredName",
        contentTypeId: "page4ContentType",
        ocrTextId: "ocrTextPage4",
        fallbackFileName: "working-sheet",
        fieldOrder: [
            "worksheetRef", "worksheetHsCode", "worksheetVehicleType", "worksheetReferenceNo",
            "worksheetVesselName", "worksheetChassisNo", "worksheetBlDate", "worksheetManufactureDate",
            "worksheetAgeDifference", "worksheetFirstRegistrationDate", "worksheetWebsiteValue",
            "worksheetLocalTaxes", "worksheetFifteenPercent", "worksheetFobValue85", "worksheetFobValue85Currency",
            "worksheetLcNo", "worksheetLcAmount", "worksheetLcBank", "worksheetLcImporter",
            "worksheetLcIssueDate", "worksheetLcExpiryDate", "worksheetLcAmendmentDate",
            "worksheetClearingAgent", "worksheetChaNo", "worksheetFiscalFob", "worksheetFiscalFreight",
            "worksheetFiscalInsurance", "worksheetFiscalOptions", "worksheetFiscalTotal",
            "worksheetFiscalTotalCurrency"
        ],
        onFilled: function () {
            formatAllAmountFields();
        }
    });

    bindAmountFormatting();
})();
