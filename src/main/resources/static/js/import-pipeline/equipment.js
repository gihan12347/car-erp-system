(function () {
    var uploadLabel = document.getElementById("uploadLabel");
    var input = document.getElementById("sheetFile");
    var status = document.getElementById("uploadStatus");
    var preview = document.getElementById("sheetPreview");
    var previewFrame = document.getElementById("sheetPreviewFrame");
    var previewEmpty = document.getElementById("sheetPreviewEmpty");
    var previewImage = document.getElementById("sheetPreviewImage");
    var previewPdf = document.getElementById("sheetPreviewPdf");
    var fileNameLabel = document.getElementById("sheetFileName");
    var fillBtn = document.getElementById("autoFillBtn");
    var previewBtn = document.getElementById("previewSheetBtn");
    var viewerClose = document.getElementById("sheetViewerClose");
    var prevEmptyBtn = document.getElementById("sheetPrevEmptyField");
    var nextEmptyBtn = document.getElementById("sheetNextEmptyField");
    var loader = document.getElementById("fillLoader");
    var documentOriginalNameInput = document.getElementById("documentOriginalName");
    var documentStoredNameInput = document.getElementById("documentStoredName");
    var documentContentTypeInput = document.getElementById("documentContentType");
    var selectedFile = null;
    var previewUrl = null;
    var previewIsPdf = false;
    var previewName = "";
    var objectUrl = null;
    var FIELD_ORDER = window.EQUIPMENT_FIELD_ORDER || [];
    var currentFieldIndex = 0;
    var detectedDocType = null;
    var JAAI_FIELD_KEYS = {
        airConditioning: true,
        powerSteering: true,
        navigation: true,
        floorMats: true,
        alloyWheels: true,
        driversAirbag: true,
        absBrakingSystem: true,
        jack: true,
        tyreWrench: true,
        chargingCable: true
    };

    if (!input) {
        return;
    }

    function getEquipmentPanels() {
        var container = document.querySelector(".equipment-fields");
        if (!container) {
            return [];
        }
        var panels = container.querySelectorAll("article.panel");
        var result = [];
        for (var i = 0; i < panels.length; i++) {
            if (panels[i].querySelector(".equipment-grid")) {
                result.push(panels[i]);
            }
        }
        return result;
    }

    function setPrompt(show, title, message) {
        var prompt = document.getElementById("equipmentDocTypePrompt");
        if (!prompt) {
            return;
        }
        prompt.hidden = !show;
        var titleEl = document.getElementById("equipmentDocTypePromptTitle");
        var msgEl = document.getElementById("equipmentDocTypePromptMessage");
        if (titleEl && title) {
            titleEl.textContent = title;
        }
        if (msgEl && message) {
            msgEl.textContent = message;
        }
    }

    function hasAnyFilledEquipmentField() {
        var checked = document.querySelector(".equipment-fields input[type='radio']:checked");
        return !!checked;
    }

    function detectTypeFromText(text) {
        if (!text) {
            return "UNKNOWN";
        }
        var upper = String(text).toUpperCase();
        if (upper.indexOf("JEVIC") >= 0
                || (upper.indexOf("INTERIOR EQUIPMENT") >= 0 && upper.indexOf("EXTERIOR EQUIPMENT") >= 0)
                || (upper.indexOf("INTERIOR EQUIPMENT") >= 0 && upper.indexOf("SAFETY EQUIPMENT") >= 0)) {
            return "JEVIC";
        }
        if (upper.indexOf("JAAI") >= 0
                || upper.indexOf("JAPAN AUTO APPRAISAL INSTITUTE") >= 0
                || upper.indexOf("LIST ACCESSORIES SHEET") >= 0) {
            return "JAAI";
        }
        return "UNKNOWN";
    }

    function applyDocumentTypeUi(docType) {
        var panels = getEquipmentPanels();
        if (docType === "EMPTY") {
            panels.forEach(function (panel) {
                panel.hidden = true;
            });
            setPrompt(
                true,
                "Upload inspection sheet to continue",
                "Upload a JEVIC or JAAI vehicle condition report on the left. The matching equipment fields will appear once the document type is identified."
            );
            updateActionButtons();
            return;
        }
        if (docType === "LOADING") {
            panels.forEach(function (panel) {
                panel.hidden = true;
            });
            setPrompt(
                true,
                "Identifying document type...",
                "Please wait while we check whether this is a JEVIC or JAAI vehicle condition report."
            );
            if (fillBtn) {
                fillBtn.disabled = true;
            }
            return;
        }

        setPrompt(false);
        var isJaai = docType === "JAAI";
        panels.forEach(function (panel) {
            panel.hidden = false;
            var fields = panel.querySelectorAll(".equipment-field");
            fields.forEach(function (field) {
                if (isJaai) {
                    field.hidden = !JAAI_FIELD_KEYS[field.id];
                } else {
                    field.hidden = false;
                }
            });
            var subgroups = panel.querySelectorAll(".equipment-subgroup");
            subgroups.forEach(function (sub) {
                sub.hidden = isJaai;
            });
        });

        updateActionButtons();
    }

    function hasSavedDocument() {
        return !!(documentStoredNameInput && documentStoredNameInput.value.trim());
    }

    function canAutoFill() {
        if (detectedDocType === "JAAI" || detectedDocType === "LOADING") {
            return false;
        }
        return !!selectedFile || hasSavedDocument();
    }

    function canPreview() {
        return !!previewUrl || hasSavedDocument();
    }

    function updateActionButtons() {
        if (fillBtn) {
            fillBtn.disabled = !canAutoFill();
        }
        if (previewBtn) {
            previewBtn.disabled = !canPreview();
        }
        if (uploadLabel) {
            uploadLabel.innerHTML = hasSavedDocument() || selectedFile
                ? '<i class="fa-solid fa-arrows-rotate"></i> Replace file'
                : '<i class="fa-solid fa-cloud-arrow-up"></i> Choose file';
        }
    }

    function setStatus(text, ok) {
        if (!status) {
            return;
        }
        status.textContent = text;
        status.className = "upload-status " + (ok ? "ok" : "err");
    }

    function showLoader(show) {
        if (!loader) {
            return;
        }
        loader.hidden = !show;
        document.body.classList.toggle("is-filling", show);
        if (fillBtn) {
            fillBtn.disabled = show || !canAutoFill();
        }
        if (previewBtn) {
            previewBtn.disabled = show || !canPreview();
        }
    }

    function clearObjectUrl() {
        if (objectUrl) {
            URL.revokeObjectURL(objectUrl);
            objectUrl = null;
        }
    }

    function isPdfType(contentType, name) {
        if (contentType && contentType.indexOf("pdf") >= 0) {
            return true;
        }
        return name && /\.pdf$/i.test(name);
    }

    function buildDocumentUrl(storedName) {
        if (!storedName) {
            return null;
        }
        return "/equipment/documents/" + encodeURIComponent(storedName);
    }

    function hideSavedPreviewElements() {
        var savedImage = document.getElementById("sheetPreviewSavedImage");
        var savedPdf = document.getElementById("sheetPreviewSavedPdf");
        if (savedImage) {
            savedImage.hidden = true;
            savedImage.removeAttribute("src");
        }
        if (savedPdf) {
            savedPdf.hidden = true;
            savedPdf.removeAttribute("src");
        }
    }

    function markDocumentReady(name) {
        if (preview) {
            preview.classList.add("has-file");
        }
        if (fileNameLabel && name) {
            fileNameLabel.textContent = name;
        }
        updateActionButtons();
    }

    function renderPreviewFrame(url, name, contentType) {
        if (!preview) {
            return;
        }
        markDocumentReady(name || "Equipment condition");
        if (previewEmpty) {
            previewEmpty.hidden = true;
        }
        hideSavedPreviewElements();
        previewIsPdf = isPdfType(contentType, name);
        previewUrl = url;
        previewName = name || "Equipment condition";
        if (previewIsPdf) {
            if (previewImage) {
                previewImage.hidden = true;
                previewImage.removeAttribute("src");
            }
            if (previewPdf) {
                previewPdf.hidden = false;
                previewPdf.src = url;
            }
        } else {
            if (previewPdf) {
                previewPdf.hidden = true;
                previewPdf.removeAttribute("src");
            }
            if (previewImage) {
                previewImage.hidden = false;
                previewImage.src = url;
            }
        }
        updateActionButtons();
        if (window.DocumentViewer) {
            DocumentViewer.refresh();
        }
    }

    function setDocumentMetadata(originalName, storedName, contentType) {
        if (documentOriginalNameInput) {
            documentOriginalNameInput.value = originalName || "";
        }
        if (documentStoredNameInput) {
            documentStoredNameInput.value = storedName || "";
        }
        if (documentContentTypeInput) {
            documentContentTypeInput.value = contentType || "";
        }
    }

    function openViewer() {
        if (!previewUrl && hasSavedDocument()) {
            previewUrl = buildDocumentUrl(documentStoredNameInput.value);
            previewName = documentOriginalNameInput
                ? documentOriginalNameInput.value
                : documentStoredNameInput.value;
            previewIsPdf = isPdfType(
                documentContentTypeInput ? documentContentTypeInput.value : "",
                previewName + " " + documentStoredNameInput.value
            );
        }
        if (!previewUrl) {
            setStatus("Upload an inspection sheet first to preview it.", false);
            return;
        }
        if (window.DocumentViewer) {
            DocumentViewer.open({
                url: previewUrl,
                title: previewName || "Equipment condition",
                isPdf: previewIsPdf
            });
        }
    }

    function closeViewer() {
        if (window.DocumentViewer) {
            DocumentViewer.close();
        }
    }

    function uploadDocument(file, onSuccess, onError) {
        var data = new FormData();
        data.append("file", file);
        var token = document.querySelector('meta[name="_csrf"]');
        var header = document.querySelector('meta[name="_csrf_header"]');
        var xhr = new XMLHttpRequest();
        xhr.open("POST", "/equipment/upload-document");
        xhr.timeout = 120000;
        if (token && header) {
            xhr.setRequestHeader(header.content, token.content);
        }
        xhr.onload = function () {
            if (xhr.status === 401 || xhr.status === 403) {
                onError("Please sign in again, then upload the document.");
                return;
            }
            try {
                var result = JSON.parse(xhr.responseText);
                if (!result.success) {
                    onError(result.message || "Could not save the document.");
                    return;
                }
                onSuccess(result);
            } catch (e) {
                onError("Could not save the document.");
            }
        };
        xhr.onerror = function () {
            onError("Upload failed.");
        };
        xhr.ontimeout = function () {
            onError("Saving the document took too long.");
        };
        xhr.send(data);
    }

    function detectDocumentType(file, onDone) {
        var data = new FormData();
        data.append("file", file);
        var token = document.querySelector('meta[name="_csrf"]');
        var header = document.querySelector('meta[name="_csrf_header"]');
        var xhr = new XMLHttpRequest();
        xhr.open("POST", "/equipment/detect-type");
        xhr.timeout = 60000;
        if (token && header) {
            xhr.setRequestHeader(header.content, token.content);
        }
        xhr.onload = function () {
            try {
                var res = JSON.parse(xhr.responseText);
                onDone((res && res.documentType) || "UNKNOWN");
            } catch (e) {
                onDone("UNKNOWN");
            }
        };
        xhr.onerror = function () {
            onDone("UNKNOWN");
        };
        xhr.ontimeout = function () {
            onDone("UNKNOWN");
        };
        xhr.send(data);
    }

    function selectFile(file) {
        selectedFile = file;
        detectedDocType = "LOADING";
        applyDocumentTypeUi("LOADING");
        setStatus("Uploading document and identifying type...", true);

        uploadDocument(file, function (result) {
            clearObjectUrl();
            objectUrl = URL.createObjectURL(file);
            previewName = result.originalName || file.name;
            previewIsPdf = !!result.pdf;

            setDocumentMetadata(result.originalName, result.storedName, result.contentType);
            renderPreviewFrame(objectUrl, previewName, result.contentType);
            previewUrl = buildDocumentUrl(result.storedName) || result.previewUrl || objectUrl;

            if (previewFrame) {
                previewFrame.scrollIntoView({ behavior: "smooth", block: "nearest" });
            }
            setStatus("Document saved. Identifying document type...", true);

            detectDocumentType(file, function (docType) {
                detectedDocType = docType;
                applyDocumentTypeUi(docType);
                if (docType === "JAAI") {
                    setStatus("JAAI certificate detected. Auto-fill is disabled for JAAI — only required JAAI fields are shown; please fill them manually.", false);
                } else if (docType === "JEVIC") {
                    setStatus("JEVIC certificate detected. Click Auto fill to read interior, exterior, and safety equipment.", true);
                } else {
                    setStatus("Document saved. Click Auto fill to read interior, exterior, and safety equipment.", true);
                }
            });
        }, function (message) {
            selectedFile = null;
            detectedDocType = hasSavedDocument() || hasAnyFilledEquipmentField() ? "UNKNOWN" : "EMPTY";
            applyDocumentTypeUi(detectedDocType);
            setStatus(message, false);
        });
    }

    function initExistingDocument() {
        if (!hasSavedDocument()) {
            detectedDocType = hasAnyFilledEquipmentField() ? "UNKNOWN" : "EMPTY";
            applyDocumentTypeUi(detectedDocType);
            return;
        }
        var ocrTextEl = document.getElementById("ocrText");
        detectedDocType = detectTypeFromText(ocrTextEl ? ocrTextEl.value : "");
        applyDocumentTypeUi(detectedDocType);
        if (detectedDocType === "JAAI") {
            setStatus("JAAI certificate detected. Auto-fill is disabled for JAAI — only required JAAI fields are shown; please fill them manually.", false);
        }
        previewName = documentOriginalNameInput
            ? documentOriginalNameInput.value
            : documentStoredNameInput.value;
        previewUrl = buildDocumentUrl(documentStoredNameInput.value);
        renderPreviewFrame(
            previewUrl,
            previewName,
            documentContentTypeInput ? documentContentTypeInput.value : ""
        );
        setStatus("Saved inspection sheet loaded. Use Auto fill to read equipment fields from the document.", true);
        updateActionButtons();
    }

    function fieldRadios(key) {
        return document.querySelectorAll('input[type="radio"][name="' + key + '"]');
    }

    function canonicalChoice(value) {
        var trimmed = String(value || "").trim().replace(/\s+/g, " ");
        var compact = trimmed.toUpperCase().replace(/ /g, "");
        if (compact === "YES" || compact === "Y") {
            return "YES";
        }
        if (compact === "NO" || compact === "N") {
            return "NO";
        }
        if (compact === "OK") {
            return "OK";
        }
        if (compact === "NA" || compact === "N/A" || compact === "N.A." || compact === "N.A"
                || compact === "NIL" || compact === "NONE" || compact === "NOTAPPLICABLE") {
            return "N/A";
        }
        return trimmed.toUpperCase();
    }

    function sameChoice(left, right) {
        var leftValue = canonicalChoice(left);
        var rightValue = canonicalChoice(right);
        return !!leftValue && leftValue === rightValue;
    }

    function fieldValue(key) {
        var radios = fieldRadios(key);
        if (radios.length) {
            for (var i = 0; i < radios.length; i++) {
                if (radios[i].checked) {
                    return radios[i].value;
                }
            }
            return "";
        }
        var el = document.getElementById(key);
        return el && el.value ? el.value : "";
    }

    function appendChoice(key, value) {
        var field = document.getElementById(key);
        if (!field) {
            return null;
        }
        var group = field.querySelector(".equipment-radio-group");
        if (!group) {
            return null;
        }
        var suffix = canonicalChoice(value).replace(/[^A-Za-z0-9]+/g, "") || "choice";
        var id = key + "_" + suffix;
        var existing = document.getElementById(id);
        if (existing) {
            return existing;
        }
        var label = document.createElement("label");
        label.className = "equipment-radio";
        label.setAttribute("for", id);
        var input = document.createElement("input");
        input.type = "radio";
        input.name = key;
        input.id = id;
        input.value = value;
        var span = document.createElement("span");
        span.textContent = value;
        label.appendChild(input);
        label.appendChild(span);
        group.appendChild(label);
        return input;
    }

    function setFieldValue(key, value) {
        var radios = fieldRadios(key);
        if (radios.length) {
            var match = null;
            Array.prototype.forEach.call(radios, function (radio) {
                if (sameChoice(radio.value, value)) {
                    match = radio;
                }
            });
            if (!match) {
                match = appendChoice(key, value);
            }
            if (match) {
                match.checked = true;
                return true;
            }
            return false;
        }
        var el = document.getElementById(key);
        if (el && "value" in el && (el.tagName === "INPUT" || el.tagName === "TEXTAREA" || el.tagName === "SELECT")) {
            el.value = value;
            return true;
        }
        return false;
    }

    function fillForm(result) {
        var fields = result.fields || {};
        var filled = 0;

        FIELD_ORDER.forEach(function (key) {
            var value = fields[key];
            if (!value) {
                return;
            }
            if (key === "chassisNo") {
                var display = document.getElementById("chassisNoDisplay");
                if (display) {
                    display.value = value;
                    filled++;
                }
                return;
            }
            if (setFieldValue(key, value)) {
                filled++;
            }
        });

        Object.keys(fields).forEach(function (key) {
            if (FIELD_ORDER.indexOf(key) >= 0) {
                return;
            }
            var value = fields[key];
            if (!value) {
                return;
            }
            if (setFieldValue(key, value)) {
                filled++;
            }
        });

        var ocr = document.getElementById("ocrText");
        if (ocr && result.rawText) {
            ocr.value = result.rawText;
        }
        return filled;
    }

    function withParseFile(callback, onError) {
        if (selectedFile) {
            callback(selectedFile);
            return;
        }
        if (!hasSavedDocument()) {
            onError("Upload an inspection sheet first.");
            return;
        }
        var url = buildDocumentUrl(documentStoredNameInput.value);
        var name = documentOriginalNameInput && documentOriginalNameInput.value
            ? documentOriginalNameInput.value
            : "inspection-sheet";
        fetch(url)
            .then(function (response) {
                if (!response.ok) {
                    throw new Error("fetch failed");
                }
                return response.blob();
            })
            .then(function (blob) {
                callback(new File([blob], name, { type: blob.type || "application/octet-stream" }));
            })
            .catch(function () {
                onError("Could not load the saved document. Upload it again.");
            });
    }

    function autoFill() {
        if (!canAutoFill()) {
            setStatus("Upload an inspection sheet first.", false);
            return;
        }
        showLoader(true);
        setStatus("Reading equipment condition document...", true);
        withParseFile(function (file) {
            var data = new FormData();
            data.append("file", file);
            data.append("provider", window.selectedOcrProvider ? window.selectedOcrProvider("") : "google");
            var token = document.querySelector('meta[name="_csrf"]');
            var header = document.querySelector('meta[name="_csrf_header"]');
            var xhr = new XMLHttpRequest();
            xhr.open("POST", "/equipment/parse-document");
            xhr.timeout = 180000;
            if (token && header) {
                xhr.setRequestHeader(header.content, token.content);
            }
            xhr.onload = function () {
                if (xhr.status === 401 || xhr.status === 403) {
                    showLoader(false);
                    setStatus("Please sign in again, then try Auto fill.", false);
                    return;
                }
                try {
                    var result = JSON.parse(xhr.responseText);
                    var filled = fillForm(result);
                    var message = result.message || ("Filled " + filled + " equipment fields from the document.");
                    setStatus(message, result.success !== false);
                } catch (e) {
                    setStatus("Could not read the inspection sheet. Fill the form manually.", false);
                }
                showLoader(false);
            };
            xhr.onerror = function () {
                showLoader(false);
                setStatus("Could not read the inspection sheet. Fill the form manually.", false);
            };
            xhr.ontimeout = function () {
                showLoader(false);
                setStatus("Reading the inspection sheet is taking too long. Please wait and try again.", false);
            };
            xhr.send(data);
        }, function (message) {
            showLoader(false);
            setStatus(message, false);
        });
    }

    input.addEventListener("change", function () {
        if (input.files && input.files[0]) {
            var file = input.files[0];
            input.value = "";
            selectFile(file);
        }
    });
    if (fillBtn) {
        fillBtn.addEventListener("click", autoFill);
    }
    if (previewBtn) {
        previewBtn.addEventListener("click", openViewer);
    }
    if (viewerClose) {
        viewerClose.addEventListener("click", closeViewer);
    }
    if (nextEmptyBtn) {
        nextEmptyBtn.addEventListener("click", function () {
            focusNextEmptyField(1);
        });
    }
    if (prevEmptyBtn) {
        prevEmptyBtn.addEventListener("click", function () {
            focusNextEmptyField(-1);
        });
    }
    document.addEventListener("keydown", function (event) {
        if (event.key === "Escape") {
            closeViewer();
        }
    });

    initExistingDocument();

    function isFieldEmpty(fieldId) {
        var value = fieldValue(fieldId);
        return !value || String(value).trim().length === 0;
    }

    function highlightField(fieldId) {
        Array.prototype.forEach.call(document.querySelectorAll(".sheet-field-target"), function (node) {
            node.classList.remove("sheet-field-target");
        });
        var el = document.getElementById(fieldId);
        if (el) {
            el.classList.add("sheet-field-target");
        }
    }

    function setCurrentIndexFromActiveElement() {
        var active = document.activeElement;
        if (!active) {
            return;
        }
        var key = active.name || active.id;
        var idx = FIELD_ORDER.indexOf(key);
        if (idx >= 0) {
            currentFieldIndex = idx;
            return;
        }
        var field = active.closest ? active.closest(".equipment-field") : null;
        if (field && field.id) {
            idx = FIELD_ORDER.indexOf(field.id);
            if (idx >= 0) {
                currentFieldIndex = idx;
            }
        }
    }

    function focusInput(fieldId) {
        var radios = fieldRadios(fieldId);
        highlightField(fieldId);
        if (radios.length) {
            var target = null;
            Array.prototype.forEach.call(radios, function (radio) {
                if (radio.checked) {
                    target = radio;
                }
            });
            if (!target) {
                target = radios[0];
            }
            target.focus();
            return true;
        }
        var el = document.getElementById(fieldId);
        if (!el) {
            return false;
        }
        el.focus();
        try {
            var v = el.value || "";
            el.setSelectionRange(v.length, v.length);
        } catch (e) {
        }
        return true;
    }

    function focusNextEmptyField(direction) {
        if (!FIELD_ORDER || !FIELD_ORDER.length) {
            return;
        }
        direction = direction || 1;
        setCurrentIndexFromActiveElement();
        var start = currentFieldIndex;
        for (var step = 0; step < FIELD_ORDER.length; step++) {
            var idx = start + step * direction;
            if (idx < 0) {
                idx = FIELD_ORDER.length - 1;
            }
            if (idx >= FIELD_ORDER.length) {
                idx = 0;
            }
            var fieldId = FIELD_ORDER[idx];
            if (isFieldEmpty(fieldId)) {
                currentFieldIndex = idx;
                focusInput(fieldId);
                return;
            }
        }
        currentFieldIndex = FIELD_ORDER.length - 1;
        focusInput(FIELD_ORDER[currentFieldIndex]);
    }
})();
