package com.dodo.website;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Lets people open a page by its folder. The one at "/" is found by Spring itself. */
@Configuration
class PageAddresses implements WebMvcConfigurer {

    @Override
    public void addViewControllers(ViewControllerRegistry pages) {
        for (String folder : new String[] {"/console", "/app"}) {
            pages.addRedirectViewController(folder, folder + "/");
            pages.addViewController(folder + "/").setViewName("forward:" + folder + "/index.html");
        }
    }
}
