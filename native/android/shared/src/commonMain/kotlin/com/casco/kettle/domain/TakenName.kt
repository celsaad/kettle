package com.casco.kettle.domain

// One rule for the three editors' Save (#609): a new item's id is its name's slug, and nothing used to
// ask whether that id was taken, so a reps "Plank" silently replaced the seeded timed one and every
// workout and session that pointed at `plank` moved with it. Import keeps replacing by id: that is the
// file's documented contract, and its preview is the review.

/**
 * The item in [items] that [name] clashes with, or null: one whose id is [name]'s slug, or whose own
 * name slugs to it, so "plank!", "Plánk" and "PLANK" all clash with a Plank. [items] are one kind's,
 * since an exercise and a workout may share a name.
 *
 * [self] is the item being edited, null for a new one. It never counts against itself, and its name is
 * checked only once its slug changes: a library that already held two same-named items, hand-edited or
 * imported, stays editable, a case or accent fix included, since there is no migration to make it
 * otherwise.
 *
 * A name with nothing to slug clashes with nothing. A new one is the no-id refusal's, which comes
 * first; an edited item keeps its id, so renaming it to emoji alone takes no id from anyone, and is
 * left to save, two such names included.
 */
fun <T> nameTakenBy(
    name: String,
    items: List<T>,
    self: T?,
    id: (T) -> String,
    nameOf: (T) -> String,
): T? {
    val slug = slugify(name)
    val unchanged = self != null && slug == slugify(nameOf(self))
    if (unchanged || slug.isEmpty()) return null
    val selfId = self?.let(id)
    return items.firstOrNull { id(it) != selfId && (id(it) == slug || slugify(nameOf(it)) == slug) }
}
