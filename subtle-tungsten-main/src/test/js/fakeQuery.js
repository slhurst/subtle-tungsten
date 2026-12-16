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

function matches(element, selector) {
    const parts = selector.match(/^([a-z]*)((?:\[[a-z-]+="[^"]*"\])*)$/);
    if (!parts) {
        throw new Error("Unsupported selector: " + selector);
    }
    return (!parts[1] || element.tag === parts[1])
        && [...parts[2].matchAll(/\[([a-z-]+)="([^"]*)"\]/g)]
            .every(([, name, value]) => element.attributes[name] === value);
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

    filter(fn) {
        return new Query(this.elements.filter((e, i) => fn.call(e, i, e)));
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

    empty() {
        return this.each((_, e) => e.childNodes = []);
    }

    addClass(names) {
        return this.each((_, e) => names.split(" ").forEach((n) => e.classes.add(n)));
    }

    removeClass(name) {
        return this.each((_, e) => e.classes.delete(name));
    }

    toggleClass(name, on) {
        return this.each((_, e) => on ? e.classes.add(name) : e.classes.delete(name));
    }

    hasClass(name) {
        return this.elements.some((e) => e.classes.has(name));
    }

    attr(name, value) {
        const values = typeof name === "object" ? name : { [name]: value };
        return this.each((_, e) => Object.entries(values).forEach(([n, v]) => e.setAttribute(n, v)));
    }
}

// A page holding an empty element for each id asked for, made when first asked for
function fakePage() {
    const byId = new Map();

    function element(id) {
        if (!byId.has(id)) {
            byId.set(id, new Element("div", id));
        }
        return byId.get(id);
    }

    function $(target) {
        if (typeof target === "function") {
            // Nothing waits for the document to be ready in these tests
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
        if (target === ".chart[data-chart]") {
            return new Query([]);
        }
        throw new Error("Unsupported selector: " + target);
    }

    return { $, element, Element };
}

module.exports = { fakePage };
