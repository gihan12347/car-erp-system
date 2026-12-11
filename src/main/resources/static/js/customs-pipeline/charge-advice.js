(function () {
    var JSON_ID = "chargeAdviceInvoiceDetailsJson";
    var BODY_ID = "chargeAdviceLinesBody";
    var ADD_BTN_ID = "addChargeAdviceLineBtn";

    function parseLines(raw) {
        if (!raw || !String(raw).trim()) {
            return [];
        }
        try {
            var parsed = JSON.parse(raw);
            return Array.isArray(parsed) ? parsed : [];
        } catch (e) {
            return [];
        }
    }

    function syncHiddenJson() {
        var tbody = document.getElementById(BODY_ID);
        var hidden = document.getElementById(JSON_ID);
        if (!tbody || !hidden) {
            return;
        }
        var lines = [];
        var rows = tbody.querySelectorAll("tr");
        Array.prototype.forEach.call(rows, function (row) {
            var item = {
                tariff: valueOf(row, "tariff"),
                description: valueOf(row, "description"),
                qty: valueOf(row, "qty"),
                tariffRate: valueOf(row, "tariffRate"),
                amountUsd: valueOf(row, "amountUsd")
            };
            if (item.tariff || item.description || item.qty || item.tariffRate || item.amountUsd) {
                lines.push(item);
            }
        });
        hidden.value = lines.length ? JSON.stringify(lines) : "";
    }

    function valueOf(row, name) {
        var input = row.querySelector('input[data-field="' + name + '"]');
        return input ? input.value.trim() : "";
    }

    function buildRow(line) {
        var tr = document.createElement("tr");
        var cols = [
            { field: "tariff", value: (line && line.tariff) || "", placeholder: "LNDVH" },
            { field: "description", value: (line && line.description) || "", placeholder: "Description" },
            { field: "qty", value: (line && line.qty) || "", placeholder: "0" },
            { field: "tariffRate", value: (line && line.tariffRate) || "", placeholder: "0.00" },
            { field: "amountUsd", value: (line && line.amountUsd) || "", placeholder: "0.00" }
        ];
        cols.forEach(function (col) {
            var td = document.createElement("td");
            var input = document.createElement("input");
            input.type = "text";
            input.setAttribute("data-field", col.field);
            input.value = col.value;
            input.placeholder = col.placeholder;
            input.autocomplete = "off";
            input.addEventListener("input", syncHiddenJson);
            input.addEventListener("change", syncHiddenJson);
            td.appendChild(input);
            tr.appendChild(td);
        });
        var actionTd = document.createElement("td");
        var removeBtn = document.createElement("button");
        removeBtn.type = "button";
        removeBtn.className = "panel-btn ghost";
        removeBtn.textContent = "×";
        removeBtn.title = "Remove line";
        removeBtn.addEventListener("click", function () {
            tr.remove();
            syncHiddenJson();
        });
        actionTd.appendChild(removeBtn);
        tr.appendChild(actionTd);
        return tr;
    }

    function renderLines(lines) {
        var tbody = document.getElementById(BODY_ID);
        if (!tbody) {
            return;
        }
        tbody.innerHTML = "";
        if (!lines || !lines.length) {
            tbody.appendChild(buildRow({}));
        } else {
            lines.forEach(function (line) {
                tbody.appendChild(buildRow(line));
            });
        }
        syncHiddenJson();
    }

    var addBtn = document.getElementById(ADD_BTN_ID);
    if (addBtn) {
        addBtn.addEventListener("click", function () {
            var tbody = document.getElementById(BODY_ID);
            if (tbody) {
                tbody.appendChild(buildRow({}));
            }
        });
    }

    var form = document.getElementById("chargeAdviceForm");
    if (form) {
        form.addEventListener("submit", syncHiddenJson);
    }

    var hidden = document.getElementById(JSON_ID);
    renderLines(parseLines(hidden ? hidden.value : ""));

    ClearanceStage({
        title: "Charge advice",
        uploadUrl: "/charge-advice/upload-document",
        parseUrl: "/charge-advice/parse-document",
        docUrlPrefix: "/charge-advice/documents/",
        originalNameId: "page6OriginalName",
        storedNameId: "page6StoredName",
        contentTypeId: "page6ContentType",
        ocrTextId: "ocrTextPage6",
        fallbackFileName: "charge-advice",
        fieldOrder: [
            "chargeAdviceReferenceNo",
            "chargeAdviceIssueDate",
            "chargeAdviceCustomerName",
            "chargeAdviceGeneratedBy",
            "chargeAdviceVesselName",
            "chargeAdviceInBoundVoyage",
            "chargeAdviceOutBoundVoyage",
            "chargeAdviceChassisNo",
            "chargeAdviceVesselNameVoyage",
            "chargeAdviceDateOfDischarge",
            "chargeAdviceDateOfDelivery",
            "chargeAdviceMtOrCbm",
            "chargeAdviceInvoiceDetailsJson",
            "chargeAdviceTotalAmountUsd",
            "chargeAdviceTotalAmountSlr",
            "chargeAdviceTotalTaxSlr",
            "chargeAdviceTotalInvoiceSlr",
            "chargeAdviceConversionRate",
            "chargeAdviceConversionDate"
        ],
        onFilled: function (result) {
            var json = result && result.fields ? result.fields[JSON_ID] : "";
            renderLines(parseLines(json));
        }
    });
})();
