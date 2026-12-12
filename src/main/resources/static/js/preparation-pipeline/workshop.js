(function () {
    var list = document.getElementById("workshopJobList");
    if (!list) {
        return;
    }

    function cards() {
        return list.querySelectorAll(".workshop-job-card");
    }

    function formatMoney(raw) {
        var cleaned = String(raw || "").replace(/,/g, "").replace(/[^\d.]/g, "");
        if (!cleaned) {
            return "";
        }
        var dot = cleaned.indexOf(".");
        var whole = dot === -1 ? cleaned : cleaned.slice(0, dot);
        var fraction = dot === -1 ? "00" : cleaned.slice(dot + 1).replace(/\./g, "").slice(0, 2);
        whole = whole.replace(/^0+(?=\d)/, "") || "0";
        while (fraction.length < 2) {
            fraction += "0";
        }
        return whole.replace(/\B(?=(\d{3})+(?!\d))/g, ",") + "." + fraction;
    }

    function moneyFields(root) {
        return (root || list).querySelectorAll('input[name$=".actualCost"]');
    }

    function formatMoneyField(field) {
        if (!field || !field.value || !String(field.value).trim()) {
            return;
        }
        field.value = formatMoney(field.value);
    }

    function bindMoneyFields(root) {
        Array.prototype.forEach.call(moneyFields(root), function (field) {
            if (field.getAttribute("data-money-bound") === "1") {
                return;
            }
            field.setAttribute("data-money-bound", "1");
            formatMoneyField(field);
            field.addEventListener("blur", function () {
                formatMoneyField(field);
            });
        });
    }

    function reindex() {
        Array.prototype.forEach.call(cards(), function (card, index) {
            card.setAttribute("data-index", String(index));
            var title = card.querySelector(".workshop-job-title");
            var summary = card.querySelector('input[name$=".jobSummary"]');
            if (title) {
                var name = summary ? summary.value.trim() : "";
                title.textContent = name || ("Job " + (index + 1));
            }
            Array.prototype.forEach.call(card.querySelectorAll("input, select, textarea"), function (field) {
                if (!field.name) {
                    return;
                }
                field.name = field.name.replace(/lines\[\d+]/g, "lines[" + index + "]");
                if (field.id) {
                    field.id = field.id.replace(/lines\d+/g, "lines" + index);
                }
            });
        });
        bindMoneyFields(list);
    }

    list.addEventListener("click", function (event) {
        var button = event.target.closest(".workshop-job-remove");
        if (!button) {
            return;
        }
        event.preventDefault();
        var card = button.closest(".workshop-job-card");
        if (card) {
            card.parentNode.removeChild(card);
            reindex();
        }
    });

    list.addEventListener("input", function (event) {
        if (event.target.name && /\.jobSummary$/.test(event.target.name)) {
            reindex();
        }
    });

    reindex();
})();
