package org.merrihurst.subtletungsten.web.controller;

import org.springframework.web.servlet.ModelAndView;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns a page's record into the model its Mustache template reads.
 * <p>
 * Mustache shows a key that nobody supplied as blank rather than failing, so a page whose model is put together key by
 * key can lose part of itself without anything noticing. A page described by a record has its keys in one place, where
 * the compiler checks what fills them. Each component is put under its own name, except that one which is null is left
 * out: a template's {@code {{#section}}} treats a missing key as false, so an optional part of a page is a nullable
 * component.
 */
final class PageModel {

    /**
     * A part that several pages share, such as the career menu, whose components a template reads at its top level as
     * if they were the page's own. Only a record can be one. It's flattened only as a direct component of a page or of
     * another part: one in a list or a map reaches the template as it is.
     */
    interface Part {
    }

    private PageModel() {
    }

    /**
     * @return the template's model: each component of the page, and of each {@link Part} it holds, by name
     * @throws IllegalArgumentException if two components would be put under the same name, which would leave the
     *                                  template showing only one of them. A null component puts nothing, so it can't
     *                                  clash
     */
    static Map<String, Object> of(Record page) {
        Map<String, Object> model = new LinkedHashMap<>();
        put(model, page);
        return model;
    }

    /**
     * @return the template, to be shown with the page's model
     */
    static ModelAndView view(String template, Record page) {
        return new ModelAndView(template, of(page));
    }

    /**
     * @param model what Spring has already put in the model, such as a controller advice's attributes, which the
     *              page's components join
     * @return the template, to be shown with that model and the page's
     * @throws IllegalArgumentException if the page has a component under a name the model already has
     */
    static ModelAndView view(String template, Record page, Map<String, Object> model) {
        of(page).forEach((name, value) -> {
            if (model.putIfAbsent(name, value) != null) {
                throw new IllegalArgumentException("The model already has a value for " + name);
            }
        });
        return new ModelAndView(template, model);
    }

    private static void put(Map<String, Object> model, Record record) {
        for (RecordComponent component : record.getClass().getRecordComponents()) {
            Object value = value(record, component);
            if (value instanceof Part part) {
                if (!(part instanceof Record parts)) {
                    throw new IllegalArgumentException(part.getClass() + " is a page part but not a record");
                }
                put(model, parts);
            } else if (value != null && model.putIfAbsent(component.getName(), value) != null) {
                throw new IllegalArgumentException("The page has two values for " + component.getName());
            }
        }
    }

    private static Object value(Record record, RecordComponent component) {
        try {
            return component.getAccessor().invoke(record);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new IllegalStateException("Can't read " + component.getName() + " of " + record.getClass(), e);
        }
    }
}
