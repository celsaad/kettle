package com.casco.kettle.shell.i18n

import androidx.compose.runtime.Composable
import com.casco.kettle.domain.equipmentMatchKey
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.equipment_ab_wheel
import com.casco.kettle.ui.res.equipment_agility_ladder
import com.casco.kettle.ui.res.equipment_ankle_weights
import com.casco.kettle.ui.res.equipment_balance_board
import com.casco.kettle.ui.res.equipment_ball
import com.casco.kettle.ui.res.equipment_barbell
import com.casco.kettle.ui.res.equipment_battle_ropes
import com.casco.kettle.ui.res.equipment_bench
import com.casco.kettle.ui.res.equipment_bike
import com.casco.kettle.ui.res.equipment_box
import com.casco.kettle.ui.res.equipment_cable_machine
import com.casco.kettle.ui.res.equipment_chair
import com.casco.kettle.ui.res.equipment_climbing_rope
import com.casco.kettle.ui.res.equipment_cones
import com.casco.kettle.ui.res.equipment_dip_bars
import com.casco.kettle.ui.res.equipment_dip_belt
import com.casco.kettle.ui.res.equipment_dumbbell
import com.casco.kettle.ui.res.equipment_elliptical
import com.casco.kettle.ui.res.equipment_ez_bar
import com.casco.kettle.ui.res.equipment_foam_roller
import com.casco.kettle.ui.res.equipment_hurdles
import com.casco.kettle.ui.res.equipment_jump_rope
import com.casco.kettle.ui.res.equipment_kettlebell
import com.casco.kettle.ui.res.equipment_landmine
import com.casco.kettle.ui.res.equipment_lat_pulldown
import com.casco.kettle.ui.res.equipment_leg_press
import com.casco.kettle.ui.res.equipment_mat
import com.casco.kettle.ui.res.equipment_medicine_ball
import com.casco.kettle.ui.res.equipment_mini_band
import com.casco.kettle.ui.res.equipment_net
import com.casco.kettle.ui.res.equipment_parallettes
import com.casco.kettle.ui.res.equipment_pilates_ring
import com.casco.kettle.ui.res.equipment_plates
import com.casco.kettle.ui.res.equipment_pull_up_bar
import com.casco.kettle.ui.res.equipment_rack
import com.casco.kettle.ui.res.equipment_racket
import com.casco.kettle.ui.res.equipment_reformer
import com.casco.kettle.ui.res.equipment_resistance_band
import com.casco.kettle.ui.res.equipment_rings
import com.casco.kettle.ui.res.equipment_rower
import com.casco.kettle.ui.res.equipment_sandbag
import com.casco.kettle.ui.res.equipment_ski_erg
import com.casco.kettle.ui.res.equipment_slam_ball
import com.casco.kettle.ui.res.equipment_sled
import com.casco.kettle.ui.res.equipment_sliders
import com.casco.kettle.ui.res.equipment_smith_machine
import com.casco.kettle.ui.res.equipment_stability_ball
import com.casco.kettle.ui.res.equipment_stair_climber
import com.casco.kettle.ui.res.equipment_step
import com.casco.kettle.ui.res.equipment_suspension_trainer
import com.casco.kettle.ui.res.equipment_table
import com.casco.kettle.ui.res.equipment_tire
import com.casco.kettle.ui.res.equipment_towel
import com.casco.kettle.ui.res.equipment_trap_bar
import com.casco.kettle.ui.res.equipment_treadmill
import com.casco.kettle.ui.res.equipment_wall
import com.casco.kettle.ui.res.equipment_wall_ball
import com.casco.kettle.ui.res.equipment_weight_vest
import com.casco.kettle.ui.res.equipment_yoga_block
import com.casco.kettle.ui.res.equipment_yoga_strap
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * Known item [key]'s name (#393), `equipment.<key>` in the bundles, or null for a key the vocabulary
 * doesn't have. Spelled out rather than looked up by name, which lint refuses; a key added to
 * `content/equipment.json` without a line here fails `EquipmentVocabularyTest`. The key is the
 * vocabulary's, never the user's spelling: match it with `knownEquipment` first, and show anything
 * that isn't known exactly as written.
 */
fun equipmentName(key: String): StringResource? = EQUIPMENT_NAMES[key]

/**
 * [item] as the reader sees it: a known item's name in their language, anything else exactly as the
 * file spells it. Looking its match key up here is `knownEquipment` against the vocabulary, since this
 * map's keys are the vocabulary's (`EquipmentVocabularyTest`), so a screen showing an item needs no
 * vocabulary at hand.
 */
@Composable
fun equipmentText(item: String): String = equipmentName(equipmentMatchKey(item))?.let { stringResource(it) } ?: item

/**
 * [equipmentText] outside a Compose UI, for the home-screen widget, which Glance draws. It blocks on `Res`'s
 * own read, and a workout can list several, so call it where the files are read, off the main thread.
 */
fun equipmentTextBlocking(item: String): String =
    equipmentName(equipmentMatchKey(item))?.let { runBlocking { getString(it) } } ?: item

/**
 * Every known item's key and its name in the reader's language, in the vocabulary's order: what the
 * exercise editor's suggestions (#395) search, so a Portuguese name finds the key it stores.
 */
@Composable
fun knownEquipmentNames(): Map<String, String> = EQUIPMENT_NAMES.mapValues { stringResource(it.value) }

private val EQUIPMENT_NAMES: Map<String, StringResource> =
    mapOf(
        "barbell" to Res.string.equipment_barbell,
        "dumbbell" to Res.string.equipment_dumbbell,
        "kettlebell" to Res.string.equipment_kettlebell,
        "plates" to Res.string.equipment_plates,
        "ez_bar" to Res.string.equipment_ez_bar,
        "trap_bar" to Res.string.equipment_trap_bar,
        "bench" to Res.string.equipment_bench,
        "rack" to Res.string.equipment_rack,
        "smith_machine" to Res.string.equipment_smith_machine,
        "cable_machine" to Res.string.equipment_cable_machine,
        "leg_press" to Res.string.equipment_leg_press,
        "lat_pulldown" to Res.string.equipment_lat_pulldown,
        "landmine" to Res.string.equipment_landmine,
        "dip_belt" to Res.string.equipment_dip_belt,
        "weight_vest" to Res.string.equipment_weight_vest,
        "sandbag" to Res.string.equipment_sandbag,
        "ankle_weights" to Res.string.equipment_ankle_weights,
        "pull_up_bar" to Res.string.equipment_pull_up_bar,
        "dip_bars" to Res.string.equipment_dip_bars,
        "rings" to Res.string.equipment_rings,
        "parallettes" to Res.string.equipment_parallettes,
        "suspension_trainer" to Res.string.equipment_suspension_trainer,
        "resistance_band" to Res.string.equipment_resistance_band,
        "mini_band" to Res.string.equipment_mini_band,
        "ab_wheel" to Res.string.equipment_ab_wheel,
        "climbing_rope" to Res.string.equipment_climbing_rope,
        "mat" to Res.string.equipment_mat,
        "reformer" to Res.string.equipment_reformer,
        "pilates_ring" to Res.string.equipment_pilates_ring,
        "stability_ball" to Res.string.equipment_stability_ball,
        "foam_roller" to Res.string.equipment_foam_roller,
        "yoga_block" to Res.string.equipment_yoga_block,
        "yoga_strap" to Res.string.equipment_yoga_strap,
        "balance_board" to Res.string.equipment_balance_board,
        "sliders" to Res.string.equipment_sliders,
        "chair" to Res.string.equipment_chair,
        "wall" to Res.string.equipment_wall,
        "step" to Res.string.equipment_step,
        "box" to Res.string.equipment_box,
        "towel" to Res.string.equipment_towel,
        "table" to Res.string.equipment_table,
        "jump_rope" to Res.string.equipment_jump_rope,
        "medicine_ball" to Res.string.equipment_medicine_ball,
        "slam_ball" to Res.string.equipment_slam_ball,
        "wall_ball" to Res.string.equipment_wall_ball,
        "battle_ropes" to Res.string.equipment_battle_ropes,
        "sled" to Res.string.equipment_sled,
        "tire" to Res.string.equipment_tire,
        "treadmill" to Res.string.equipment_treadmill,
        "bike" to Res.string.equipment_bike,
        "rower" to Res.string.equipment_rower,
        "ski_erg" to Res.string.equipment_ski_erg,
        "elliptical" to Res.string.equipment_elliptical,
        "stair_climber" to Res.string.equipment_stair_climber,
        "ball" to Res.string.equipment_ball,
        "cones" to Res.string.equipment_cones,
        "agility_ladder" to Res.string.equipment_agility_ladder,
        "hurdles" to Res.string.equipment_hurdles,
        "racket" to Res.string.equipment_racket,
        "net" to Res.string.equipment_net,
    )
