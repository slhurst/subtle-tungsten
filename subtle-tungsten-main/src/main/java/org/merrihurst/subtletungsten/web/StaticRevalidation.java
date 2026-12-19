package org.merrihurst.subtletungsten.web;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

/**
 * Tells the browser whether its copy of a static file (the page's scripts, styles and webjars) is still current by a
 * hash of the file's content, which it checks before every use because {@code application.properties} serves them
 * with {@code Cache-Control: no-cache} and no Last-Modified.
 * <p>
 * The pages' scripts are served at fixed paths, and the 3D stage is a graph of ES modules (moments3d.js and its parts,
 * which import each other by relative paths, and three.js through the import map). Left to themselves, browsers cache
 * such files for a while on a guess from their Last-Modified, so after a deploy a page could pair a new file with an
 * old one it still holds. Revalidating each one costs a 304 per file per page, where versioning the paths instead
 * would need every template, the import map and each {@code import()} rewritten, and relative imports between
 * separately versioned files would still mix. Last-Modified can't be the validator: a webjar's entries carry a fixed
 * timestamp whatever its version, so three.js could be upgraded and still be answered with a 304. A hash of the
 * content can't be fooled that way.
 * <p>
 * The filter covers only scripts, styles and webjars, because {@code static/} holds nothing else. A static file of
 * another kind (an image, a font) would be served {@code no-cache} with no validator, so downloaded on every use: add
 * its pattern here with it.
 */
@Configuration(proxyBeanMethods = false)
public class StaticRevalidation {

    @Bean
    public FilterRegistrationBean<ShallowEtagHeaderFilter> staticEtags() {
        FilterRegistrationBean<ShallowEtagHeaderFilter> registration =
                new FilterRegistrationBean<>(new ShallowEtagHeaderFilter());
        registration.addUrlPatterns("*.js", "*.css", "/webjars/*");
        return registration;
    }
}
