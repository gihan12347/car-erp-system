(function () {
    var pendingForm = null;
    var modal = null;
    var lastFocus = null;

    function build() {
        modal = document.createElement("div");
        modal.className = "confirm-modal";
        modal.hidden = true;
        modal.innerHTML =
            '<button type="button" class="confirm-modal-backdrop" data-confirm-cancel aria-label="Cancel"></button>' +
            '<div class="confirm-modal-dialog" role="dialog" aria-modal="true" aria-labelledby="confirmModalTitle">' +
                '<p class="confirm-modal-kicker">Please confirm</p>' +
                '<h2 id="confirmModalTitle">Delete vehicle</h2>' +
                '<p class="confirm-modal-message" id="confirmModalMessage"></p>' +
                '<div class="confirm-modal-actions">' +
                    '<button type="button" class="panel-btn ghost" data-confirm-cancel>Cancel</button>' +
                    '<button type="button" class="panel-btn is-danger" data-confirm-accept>Delete</button>' +
                '</div>' +
            '</div>';
        document.body.appendChild(modal);
        modal.addEventListener("click", function (event) {
            if (event.target.closest("[data-confirm-cancel]")) {
                close();
            } else if (event.target.closest("[data-confirm-accept]")) {
                accept();
            }
        });
        document.addEventListener("keydown", function (event) {
            if (modal.hidden || event.key !== "Escape") {
                return;
            }
            event.preventDefault();
            close();
        });
    }

    function show(form) {
        if (!modal) {
            build();
        }
        var message = form.getAttribute("data-confirm") || "This cannot be undone.";
        var title = form.getAttribute("data-confirm-title") || "Confirm";
        var action = form.getAttribute("data-confirm-action") || "Delete";
        modal.querySelector("#confirmModalTitle").textContent = title;
        modal.querySelector("#confirmModalMessage").textContent = message;
        modal.querySelector("[data-confirm-accept]").textContent = action;
        pendingForm = form;
        lastFocus = document.activeElement;
        modal.hidden = false;
        document.body.classList.add("confirm-open");
        modal.querySelector("[data-confirm-accept]").focus();
    }

    function close() {
        if (!modal || modal.hidden) {
            return;
        }
        modal.hidden = true;
        document.body.classList.remove("confirm-open");
        pendingForm = null;
        if (lastFocus && lastFocus.focus) {
            lastFocus.focus();
        }
    }

    function accept() {
        var form = pendingForm;
        close();
        if (!form) {
            return;
        }
        form.setAttribute("data-confirm-ok", "1");
        if (typeof form.requestSubmit === "function") {
            form.requestSubmit();
        } else {
            form.submit();
        }
    }

    document.addEventListener("submit", function (event) {
        var form = event.target;
        if (!form || !form.getAttribute || !form.getAttribute("data-confirm")) {
            return;
        }
        if (form.getAttribute("data-confirm-ok") === "1") {
            form.removeAttribute("data-confirm-ok");
            return;
        }
        event.preventDefault();
        show(form);
    }, true);
})();
