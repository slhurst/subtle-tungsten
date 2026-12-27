// Just enough of jQuery for the functions under test, over a tree of plain objects, so that the tests need no packages.
// A method or selector the scripts start to use and this lacks fails the test, rather than quietly doing nothing.

class Element {
    constructor(tag, id) {
        this.tag = tag;
        this.id = id;
        this.parent = null;
        this.childNodes = [];
        this.attributes = {};
        this.classes = new Set();
        this.handlers = [];
    }

    // As a browser's, for data- attributes of one word
    get dataset() {
        return Object.fromEntries(Object.entries(this.attributes)
            .filter(([name]) => name.startsWith("data-"))
            .map(([name, value]) => [name.slice(5), value]));
    }

    setAttribute(name, value) {
        this.attributes[name] = String(value);
    }

    getAttribute(name) {
        return this.attributes[name];
    }

    appendChild(child) {
        if (typeof child !== "string") {
            // Moved, as a browser moves an element appended elsewhere
            if (child.parent) {
                child.parent.childNodes.splice(child.parent.childNodes.indexOf(child), 1);
            }
            child.parent = this;
        }
        this.childNodes.push(child);
        return child;
    }

    get textContent() {
        return this.childNodes.map((n) => typeof n === "string" ? n : n.textContent).join("");
    }

    set textContent(text) {
        this.childNodes = [String(text)];
    }

    elements() {
        return this.childNodes.filter((n) => typeof n !== "string");
    }

    detach() {
        if (this.parent) {
            this.parent.childNodes.splice(this.parent.childNodes.indexOf(this), 1);
            this.parent = null;
            this.removed = true;
        }
    }
}

// Selectors as jQuery takes them, as far as the scripts use them: lists, descendants, tags, ids, classes, attributes
// (with or without a value) and the :visible, :enabled, :disabled, :checked and :not() pseudo-classes. A selector is cut at its
// commas and spaces before anything else, so a list inside :not() or a value holding either is refused, as are the
// child and sibling combinators
const SIMPLE = /^(?:([a-z]+)|#([\w-]+)|\.([\w-]+)|\[([a-z-]+)(?:=(?:"([^"]*)"|([\w-]+)))?\]|:(visible|enabled|disabled|checked)|:not\(([^)]*)\))/;

// Only form controls can be enabled, as in a browser
const CONTROLS = new Set(["button", "input", "select", "textarea", "option", "fieldset"]);

function visible(element) {
    for (let e = element; e; e = e.parent) {
        if (e.hidden) {
            return false;
        }
    }
    return true;
}

function matchesCompound(element, compound) {
    let rest = compound;
    while (rest) {
        const part = rest.match(SIMPLE);
        if (!part) {
            throw new Error("Unsupported selector: " + compound);
        }
        const [all, tag, id, cls, attribute, quoted, bare, pseudo, not] = part;
        const value = quoted ?? bare;
        const ok = tag ? element.tag === tag
            : id ? element.id === id
            : cls ? element.classes.has(cls)
            : attribute ? (value === undefined ? attribute in element.attributes
                : element.attributes[attribute] === value)
            : pseudo === "visible" ? visible(element)
            : pseudo === "enabled" ? CONTROLS.has(element.tag) && !element.disabled
            : pseudo === "disabled" ? CONTROLS.has(element.tag) && Boolean(element.disabled)
            : pseudo === "checked" ? Boolean(element.checked)
            : !matchesCompound(element, not);
        if (!ok) {
            return false;
        }
        rest = rest.slice(all.length);
    }
    return true;
}

// A descendant selector matches when its last part does and each earlier part matches some ancestor, in order
function matchesComplex(element, complex) {
    const compounds = complex.trim().split(/\s+/);
    if (!matchesCompound(element, compounds.pop())) {
        return false;
    }
    let ancestor = element.parent;
    while (compounds.length) {
        while (ancestor && !matchesCompound(ancestor, compounds[compounds.length - 1])) {
            ancestor = ancestor.parent;
        }
        if (!ancestor) {
            return false;
        }
        compounds.pop();
        ancestor = ancestor.parent;
    }
    return true;
}

function matches(element, selector) {
    return selector.split(",").some((complex) => matchesComplex(element, complex));
}

function descendants(element) {
    return element.elements().flatMap((child) => [child, ...descendants(child)]);
}

function closest(element, selector, before = null) {
    for (let e = element; e && e !== before; e = e.parent) {
        if (matches(e, selector)) {
            return e;
        }
    }
    return null;
}

function unique(elements) {
    return [...new Set(elements)];
}

// Runs the handlers for an event on the target and then on each of its ancestors, as a browser bubbles it. Focusing
// an element makes it the document's active element. props: what else the event carries, such as a key
function dispatch(target, type, props = {}) {
    let stopped = false;
    const event = {
        type, target, originalEvent: {}, defaultPrevented: false,
        preventDefault() {
            this.defaultPrevented = true;
        },
        stopPropagation() {
            stopped = true;
        },
        ...props
    };
    if (type === "focus") {
        let top = target;
        while (top.parent) {
            top = top.parent;
        }
        top.activeElement = target;
    }
    for (let node = target; node && !stopped; node = node.parent) {
        node.handlers.filter((h) => h.type === type).forEach((h) => {
            const at = h.selector ? closest(target, h.selector, node) : node;
            if (at) {
                h.fn.call(at, event);
            }
        });
    }
    return event;
}

class Query {
    constructor(elements) {
        this.elements = elements;
        this.length = elements.length;
        elements.forEach((e, i) => this[i] = e);
    }

    each(fn) {
        this.elements.forEach((e, i) => fn.call(e, i, e));
        return this;
    }

    children(selector) {
        return new Query(this.elements.flatMap((e) => e.elements())
            .filter((e) => !selector || matches(e, selector)));
    }

    first() {
        return new Query(this.elements.slice(0, 1));
    }

    filter(test) {
        return new Query(this.elements.filter((e, i) => typeof test === "string" ? matches(e, test) : test.call(e, i, e)));
    }

    not(selector) {
        return new Query(this.elements.filter((e) => !matches(e, selector)));
    }

    is(selector) {
        return this.elements.some((e) => matches(e, selector));
    }

    eq(index) {
        const at = index < 0 ? this.elements.length + index : index;
        return new Query(at < 0 ? [] : this.elements.slice(at, at + 1));
    }

    find(selector) {
        return new Query(unique(this.elements.flatMap((e) => descendants(e).filter((d) => matches(d, selector)))));
    }

    parent() {
        return new Query(unique(this.elements.map((e) => e.parent).filter(Boolean)));
    }

    closest(selector) {
        return new Query(unique(this.elements.map((e) => closest(e, selector)).filter(Boolean)));
    }

    text(value) {
        if (value === undefined) {
            return this.elements.map((e) => e.textContent).join("");
        }
        return this.each((_, e) => e.textContent = value);
    }

    append(...content) {
        return this.each((_, e) => content.flat().forEach((item) => {
            if (typeof item === "string" || item instanceof Element) {
                e.appendChild(item);
            } else {
                [...item.elements].forEach((child) => e.appendChild(child));
            }
        }));
    }

    prepend(content) {
        return this.each((_, e) => [...content.elements].reverse().forEach((child) => {
            child.parent = e;
            e.childNodes.unshift(child);
        }));
    }

    replaceWith(content) {
        return this.each((_, e) => {
            const siblings = e.parent.childNodes;
            content.elements.forEach((child) => child.parent = e.parent);
            siblings.splice(siblings.indexOf(e), 1, ...content.elements);
            e.parent = null;
        });
    }

    remove() {
        return this.each((_, e) => e.detach());
    }

    // As a browser's, a list emptied of its options has no value until given new ones
    empty() {
        return this.each((_, e) => {
            e.childNodes = [];
            delete e.value;
        });
    }

    // Properties are kept on the element itself, as a browser's are
    prop(name, value) {
        if (value === undefined) {
            return this.elements.length ? this.elements[0][name] : undefined;
        }
        return this.each((_, e) => e[name] = value);
    }

    // A list of options has the value of the one chosen, or of its first if none is
    val(value) {
        if (value === undefined) {
            const e = this.elements[0];
            if (!e) {
                return undefined;
            }
            const options = e.elements().filter((o) => o.tag === "option").map((o) => o.value);
            return options.length && !options.includes(e.value) ? options[0] : e.value;
        }
        return this.each((_, e) => e.value = String(value));
    }

    // A test gives an element its width, as layout would; one with none isn't shown
    width() {
        return this.elements.length ? this.elements[0].width || 0 : undefined;
    }

    // Handlers are kept by the event's name, without a namespace, and may be delegated to the descendants a selector
    // matches
    on(events, selector, handler) {
        const [delegate, fn] = handler ? [selector, handler] : [null, selector];
        return this.each((_, e) => events.split(" ").forEach((name) =>
            e.handlers.push({ type: name.split(".")[0], selector: delegate, fn })));
    }

    trigger(type) {
        return this.each((_, e) => dispatch(e, type));
    }

    addClass(names) {
        return this.each((_, e) => names.split(" ").forEach((n) => e.classes.add(n)));
    }

    removeClass(name) {
        return this.each((_, e) => e.classes.delete(name));
    }

    toggleClass(name, on) {
        return this.each((_, e) => name.split(" ").forEach((n) => on ? e.classes.add(n) : e.classes.delete(n)));
    }

    hasClass(name) {
        return this.elements.some((e) => e.classes.has(name));
    }

    attr(name, value) {
        if (typeof name === "string" && value === undefined) {
            return this.elements.length ? this.elements[0].getAttribute(name) : undefined;
        }
        const values = typeof name === "object" ? name : { [name]: value };
        return this.each((_, e) => Object.entries(values).forEach(([n, v]) => e.setAttribute(n, v)));
    }
}

// A page holding an empty element for each id asked for, made when first asked for, under the document. A test can
// add elements of its own, of the tag a script expects, with add.
function fakePage() {
    const byId = new Map();
    const document = new Element("html");
    document.getElementById = element;
    document.createElementNS = (_, tag) => new Element(tag);
    document.createTextNode = (text) => String(text);

    function element(id) {
        if (!byId.has(id)) {
            byId.set(id, document.appendChild(new Element("div", id)));
        }
        return byId.get(id);
    }

    // properties: given to the element, such as hidden, disabled or checked; attributes and classes too
    function add(tag, id, parent = document, { attributes = {}, classes = [], ...properties } = {}) {
        const made = new Element(tag, id);
        Object.entries(attributes).forEach(([name, value]) => made.setAttribute(name, value));
        classes.forEach((name) => made.classes.add(name));
        Object.assign(made, properties);
        if (id) {
            byId.set(id, made);
        }
        return parent.appendChild(made);
    }

    const ready = [];

    function $(target) {
        if (typeof target === "function") {
            // Nothing waits for the document to be ready in these tests, unless a test runs what was waiting
            ready.push(target);
            return undefined;
        }
        if (target instanceof Element) {
            return new Query([target]);
        }
        const made = target.match(/^<([a-z]+)>$/);
        if (made) {
            return new Query([new Element(made[1])]);
        }
        const ids = target.split(", ").map((part) => part.match(/^#(\w+)$/));
        if (ids.every(Boolean)) {
            // An element removed from the page, as the "nothing yet" line is, is no longer found
            return new Query(ids.map((m) => element(m[1])).filter((e) => !e.removed));
        }
        // Unlike an id, these find only what's on the page, as a browser's would
        return new Query(descendants(document).filter((e) => matches(e, target)));
    }

    return {
        $, element, add, document, Element, dispatch,
        ready: () => ready.splice(0).forEach((fn) => fn())
    };
}

module.exports = { fakePage };
