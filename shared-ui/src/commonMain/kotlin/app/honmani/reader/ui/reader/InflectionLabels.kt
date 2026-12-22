package app.honmani.reader.ui.reader

import app.honmani.reader.lookup.Inflection
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.inflection_adverb
import app.honmani.reader.sharedui.resources.inflection_attempt
import app.honmani.reader.sharedui.resources.inflection_causative
import app.honmani.reader.sharedui.resources.inflection_causative_short
import app.honmani.reader.sharedui.resources.inflection_classical
import app.honmani.reader.sharedui.resources.inflection_command_polite
import app.honmani.reader.sharedui.resources.inflection_completion
import app.honmani.reader.sharedui.resources.inflection_conditional_ba
import app.honmani.reader.sharedui.resources.inflection_conditional_tara
import app.honmani.reader.sharedui.resources.inflection_contempt
import app.honmani.reader.sharedui.resources.inflection_desire_of_others
import app.honmani.reader.sharedui.resources.inflection_direction
import app.honmani.reader.sharedui.resources.inflection_easy
import app.honmani.reader.sharedui.resources.inflection_giving
import app.honmani.reader.sharedui.resources.inflection_hard
import app.honmani.reader.sharedui.resources.inflection_imperative
import app.honmani.reader.sharedui.resources.inflection_negative
import app.honmani.reader.sharedui.resources.inflection_negative_volitional
import app.honmani.reader.sharedui.resources.inflection_noun
import app.honmani.reader.sharedui.resources.inflection_passive
import app.honmani.reader.sharedui.resources.inflection_past
import app.honmani.reader.sharedui.resources.inflection_polite
import app.honmani.reader.sharedui.resources.inflection_potential
import app.honmani.reader.sharedui.resources.inflection_potential_or_passive
import app.honmani.reader.sharedui.resources.inflection_preparation
import app.honmani.reader.sharedui.resources.inflection_progressive
import app.honmani.reader.sharedui.resources.inflection_receiving
import app.honmani.reader.sharedui.resources.inflection_request
import app.honmani.reader.sharedui.resources.inflection_resulting_state
import app.honmani.reader.sharedui.resources.inflection_rough
import app.honmani.reader.sharedui.resources.inflection_seemingly
import app.honmani.reader.sharedui.resources.inflection_stem
import app.honmani.reader.sharedui.resources.inflection_suru_verb
import app.honmani.reader.sharedui.resources.inflection_tari
import app.honmani.reader.sharedui.resources.inflection_te
import app.honmani.reader.sharedui.resources.inflection_te_wa
import app.honmani.reader.sharedui.resources.inflection_too_much
import app.honmani.reader.sharedui.resources.inflection_volitional
import app.honmani.reader.sharedui.resources.inflection_want
import app.honmani.reader.sharedui.resources.inflection_while
import app.honmani.reader.sharedui.resources.inflection_without
import org.jetbrains.compose.resources.StringResource

/** Label for an [Inflection], with a short note on what it means. */
fun Inflection.labelRes(): StringResource = when (this) {
    Inflection.NEGATIVE -> Res.string.inflection_negative
    Inflection.PAST -> Res.string.inflection_past
    Inflection.TE -> Res.string.inflection_te
    Inflection.POLITE -> Res.string.inflection_polite
    Inflection.POTENTIAL -> Res.string.inflection_potential
    Inflection.PASSIVE -> Res.string.inflection_passive
    Inflection.POTENTIAL_OR_PASSIVE -> Res.string.inflection_potential_or_passive
    Inflection.CAUSATIVE -> Res.string.inflection_causative
    Inflection.CAUSATIVE_SHORT -> Res.string.inflection_causative_short
    Inflection.VOLITIONAL -> Res.string.inflection_volitional
    Inflection.IMPERATIVE -> Res.string.inflection_imperative
    Inflection.CONDITIONAL_BA -> Res.string.inflection_conditional_ba
    Inflection.CONDITIONAL_TARA -> Res.string.inflection_conditional_tara
    Inflection.TARI -> Res.string.inflection_tari
    Inflection.WANT -> Res.string.inflection_want
    Inflection.STEM -> Res.string.inflection_stem
    Inflection.PROGRESSIVE -> Res.string.inflection_progressive
    Inflection.COMPLETION -> Res.string.inflection_completion
    Inflection.PREPARATION -> Res.string.inflection_preparation
    Inflection.RESULTING_STATE -> Res.string.inflection_resulting_state
    Inflection.ATTEMPT -> Res.string.inflection_attempt
    Inflection.GIVING -> Res.string.inflection_giving
    Inflection.RECEIVING -> Res.string.inflection_receiving
    Inflection.REQUEST -> Res.string.inflection_request
    Inflection.DESIRE_OF_OTHERS -> Res.string.inflection_desire_of_others
    Inflection.DIRECTION -> Res.string.inflection_direction
    Inflection.WHILE -> Res.string.inflection_while
    Inflection.COMMAND_POLITE -> Res.string.inflection_command_polite
    Inflection.TOO_MUCH -> Res.string.inflection_too_much
    Inflection.SEEMINGLY -> Res.string.inflection_seemingly
    Inflection.EASY -> Res.string.inflection_easy
    Inflection.HARD -> Res.string.inflection_hard
    Inflection.WITHOUT -> Res.string.inflection_without
    Inflection.ADVERB -> Res.string.inflection_adverb
    Inflection.NOUN -> Res.string.inflection_noun
    Inflection.SURU_VERB -> Res.string.inflection_suru_verb
    Inflection.NEGATIVE_VOLITIONAL -> Res.string.inflection_negative_volitional
    Inflection.TE_WA -> Res.string.inflection_te_wa
    Inflection.CLASSICAL -> Res.string.inflection_classical
    Inflection.ROUGH -> Res.string.inflection_rough
    Inflection.CONTEMPT -> Res.string.inflection_contempt
}
