package com.banglakeys.app

/**
 * Presentation styles for the keyboard's expandable Extra Features Tools Dock
 * triggered by the left-side ^ / v Up-Down toggle button.
 */
enum class ToolDrawerStyle(
    val id: String,
    val labelEn: String,
    val labelBn: String,
    val shortTagEn: String,
    val shortTagBn: String,
    val descEn: String,
    val descBn: String,
) {
    TOP_BAR(
        id = "top_bar",
        labelEn = "Top Extra Bar",
        labelBn = "উপরে এক্সট্রা বার",
        shortTagEn = "Top Bar",
        shortTagBn = "উপর বার",
        descEn = "Extra Tools bar expands directly above the Suggestion bar",
        descBn = "সাজেশন বারের ঠিক উপরে আলাদা এক্সট্রা টুলস বার খুলবে",
    ),
    BOTTOM_SHEET(
        id = "bottom_sheet",
        labelEn = "Slide-Up Sheet",
        labelBn = "নিচ থেকে শীট",
        shortTagEn = "Sheet",
        shortTagBn = "শীট",
        descEn = "Rises smoothly from the bottom of the keyboard like a sheet",
        descBn = "কীবোর্ডের নিচ থেকে মসৃণভাবে শীটের মতো উপরে উঠে আসবে",
    ),
    SIDE_RAIL(
        id = "side_rail",
        labelEn = "Left Side Rail",
        labelBn = "সাইড বার রেল",
        shortTagEn = "Side Rail",
        shortTagBn = "সাইড রেল",
        descEn = "Vertical sidebar slides along the left edge beside the keys",
        descBn = "কীবোর্ডের বাম পাশ দিয়ে লম্বা সাইড বার লাইন হিসেবে উঠবে",
    ),
    FLOATING_DECK(
        id = "floating_deck",
        labelEn = "Floating Tool Deck",
        labelBn = "ফ্লোটিং ডেক",
        shortTagEn = "Floating",
        shortTagBn = "ফ্লোটিং",
        descEn = "Frosted rounded 2x4 tool card floating neatly over the keys",
        descBn = "কীবোর্ডের ওপর গ্লাস-কার্ডের মতো ভেসে থাকা ২x৪ টুল ডেক",
    );

    fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn

    fun shortTag(isBn: Boolean): String = if (isBn) shortTagBn else shortTagEn

    fun desc(isBn: Boolean): String = if (isBn) descBn else descEn

    fun next(): ToolDrawerStyle = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromId(raw: String?): ToolDrawerStyle =
            entries.firstOrNull { it.id == raw || it.name == raw } ?: TOP_BAR
    }
}
