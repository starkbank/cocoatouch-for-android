package UIKit.nib


// Checks a xib against what the nib builder reads, without building anything: every element,
// attribute, value and key the builder does not decode, and every custom class, outlet and action
// that does not resolve. Each problem is one line; it starts with "unsupported" (the builder would
// not read it), "unresolved" (a name the given classes lack) or "malformed" (not XML).
object NibValidator {

    // `resolveClass` is given a customClass name ("AvatarView") or a UIKit class name ("UILabel")
    // and returns the class, or null when it is not known (then nothing is checked against it).
    fun validate(xibText: String, resolveClass: (String) -> Class<*>?): List<String> {
        val root = try {
            NibXmlReader.read(xibText, "xib")
        } catch (error: IllegalStateException) {
            return listOf("malformed: ${error.message}")
        }
        val problems = ArrayList<String>()
        checkVocabulary(root, null, root, problems)
        checkNames(root, resolveClass, problems)
        return problems
    }

    private fun checkVocabulary(element: NibElement, parent: NibElement?, owner: NibElement, problems: MutableList<String>) {
        val where = if (element.id != null) element else owner
        val spec = NibVocabulary.elements[element.tag]
        if (spec == null) {
            problems.add("unsupported element <${element.tag}> in <${parent?.tag}> at ${where.description}")
            return
        }
        for ((name, value) in element.attributes) {
            if (!spec.attributes.containsKey(name)) {
                problems.add("unsupported attribute ${element.tag}.${name} at ${where.description}")
                continue
            }
            val allowed = spec.attributes[name] ?: continue
            if (!allowed.contains(value)) {
                problems.add("unsupported value ${element.tag}.${name}=\"${value}\" at ${where.description}")
            }
        }
        if (!NibVocabulary.allowsKey(element.tag, parent?.tag, element.key)) {
            problems.add("unsupported key <${element.tag} key=\"${element.key ?: ""}\"> in <${parent?.tag}> at ${where.description}")
        }
        if (element.tag == "constraint") {
            checkMultiplier(element, problems)
        }
        for (child in element.children) {
            checkVocabulary(child, element, where, problems)
        }
    }

    private fun checkMultiplier(element: NibElement, problems: MutableList<String>) {
        val multiplier = element["multiplier"] ?: return
        if (NibText.multiplier(multiplier) == null) {
            problems.add("unsupported value constraint.multiplier=\"${multiplier}\" at ${element.description}")
        }
    }

    private fun checkNames(root: NibElement, resolveClass: (String) -> Class<*>?, problems: MutableList<String>) {
        val byId = LinkedHashMap<String, NibElement>()
        val sources = ArrayList<Pair<NibElement, NibElement>>()
        collect(root, null, byId, sources)
        val classes = LinkedHashMap<String, Class<*>?>()
        for ((id, element) in byId) {
            classes[id] = classOf(element, resolveClass, problems)
        }
        for ((connections, source) in sources) {
            val sourceClass = source.id?.let { classes[it] }
            for (connection in connections.children) {
                val destination = connection["destination"]?.let { byId[it] }
                if (destination == null) {
                    problems.add("unresolved destination ${connection["destination"]} of ${connection.tag} at ${source.description}")
                    continue
                }
                checkConnection(connection, source, sourceClass, classes[destination.id], problems)
            }
        }
    }

    private fun collect(
        element: NibElement,
        parent: NibElement?,
        byId: MutableMap<String, NibElement>,
        sources: MutableList<Pair<NibElement, NibElement>>
    ) {
        val id = element.id
        // Constraints are objects too: a constraint outlet points at one.
        if (id != null && element.tag != "outlet" && element.tag != "outletCollection" && element.tag != "action") {
            byId[id] = element
        }
        if (element.tag == "connections" && parent != null) {
            sources.add(Pair(element, parent))
        }
        for (child in element.children) {
            collect(child, element, byId, sources)
        }
    }

    private fun classOf(element: NibElement, resolveClass: (String) -> Class<*>?, problems: MutableList<String>): Class<*>? {
        val custom = element["customClass"]
        if (element.tag == "placeholder") {
            if (element["placeholderIdentifier"] != "IBFilesOwner" || custom == null) {
                return null
            }
        }
        if (custom != null) {
            val resolved = resolveClass(custom)
            if (resolved == null) {
                problems.add("unresolved class ${custom} at ${element.description}")
            }
            return resolved
        }
        if (element.tag == "constraint") {
            return resolveClass("NSLayoutConstraint")
        }
        val name = NibVocabulary.objectClasses[element.tag] ?: return null
        return resolveClass(name)
    }

    private fun checkConnection(
        connection: NibElement,
        source: NibElement,
        sourceClass: Class<*>?,
        destinationClass: Class<*>?,
        problems: MutableList<String>
    ) {
        when (connection.tag) {
            "outlet" -> checkOutlet(connection, source, sourceClass, destinationClass, problems)
            "outletCollection" -> checkOutletCollection(connection, source, sourceClass, problems)
            "action" -> checkAction(connection, source, destinationClass, problems)
        }
    }

    private fun checkOutlet(
        connection: NibElement,
        source: NibElement,
        sourceClass: Class<*>?,
        destinationClass: Class<*>?,
        problems: MutableList<String>
    ) {
        val name = connection["property"] ?: return
        if (sourceClass == null) {
            return
        }
        val property = NibReflection.property(sourceClass, name)
        if (property == null) {
            problems.add("unresolved outlet ${sourceClass.simpleName}.${name} at ${source.description}")
            return
        }
        if (destinationClass != null && !property.type.isPrimitive && !property.type.isAssignableFrom(destinationClass)) {
            problems.add("unresolved outlet ${sourceClass.simpleName}.${name}: ${property.type.simpleName} cannot hold ${destinationClass.simpleName} at ${source.description}")
        }
    }

    private fun checkOutletCollection(connection: NibElement, source: NibElement, sourceClass: Class<*>?, problems: MutableList<String>) {
        val name = connection["property"] ?: return
        if (sourceClass == null || name == "gestureRecognizers" && NibVocabulary.viewClasses.containsKey(source.tag)) {
            return
        }
        val property = NibReflection.property(sourceClass, name)
        if (property == null || !property.type.isAssignableFrom(java.util.ArrayList::class.java)) {
            problems.add("unresolved outlet collection ${sourceClass.simpleName}.${name} at ${source.description}")
        }
    }

    private fun checkAction(connection: NibElement, source: NibElement, targetClass: Class<*>?, problems: MutableList<String>) {
        val selector = connection["selector"] ?: return
        if (targetClass == null) {
            return
        }
        if (NibReflection.action(targetClass, selector) == null) {
            problems.add("unresolved action ${targetClass.simpleName}.${selector} at ${source.description}")
        }
    }
}
