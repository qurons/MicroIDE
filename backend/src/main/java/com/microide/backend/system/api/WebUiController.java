package com.microide.backend.system.api;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Routes friendly SPA paths (`/admin`, `/portal`) to the built-in Obsidian Studio Web UI (`index.html`). */
@Controller
class WebUiController {

    @GetMapping({"/admin", "/admin/", "/portal", "/portal/"})
    String forwardToWebUi() {
        return "forward:/index.html";
    }
}
