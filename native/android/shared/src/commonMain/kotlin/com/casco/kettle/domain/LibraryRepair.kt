package com.casco.kettle.domain

/**
 * What [repairLibrary] made of a file: the repaired [text], and, by program id, where each slot it
 * relabelled moved, which the launch carries the logged sessions along by (#461).
 */
class LibraryRepair(
    val text: String,
    val slotMoves: Map<String, Map<Slot, Slot?>>,
)
