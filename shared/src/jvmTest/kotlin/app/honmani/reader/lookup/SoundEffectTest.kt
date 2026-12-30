package app.honmani.reader.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundEffectTest {
    @Test
    fun aKanaDrawnOutIsASound() {
        for (sound in listOf("るルルルル", "プルルルル", "あああっ！", "うぅぅ…", "ガガガ")) assertTrue(sound, SoundEffect.isSound(sound))
    }

    @Test
    fun wordsAreNone() {
        for (word in listOf("ドキドキ", "いいえ", "すすす手", "はは", "そーーーっと", "ここここまで来い", "", "！！！")) assertFalse(word, SoundEffect.isSound(word))
    }

    @Test
    fun katakanaCutShortMayBeASound() {
        for (sound in listOf("ポタッ", "ガシャーンッ", "バンッ！")) assertTrue(sound, SoundEffect.mayBeSound(sound))
        for (word in listOf("ポスト", "きっと", "ッ", "田中ッ", "")) assertFalse(word, SoundEffect.mayBeSound(word))
    }

    @Test
    fun halfOfADoubledSound() {
        assertEquals("ゴシゴシ", SoundEffect.doubled("ゴシ"))
        for (other in listOf("ごし", "ガガ", "ゴ", "ドキドキ", "越し")) assertNull(other, SoundEffect.doubled(other))
    }

    @Test
    fun katakanaThatRepeatsItselfIsASoundAndNoName() {
        for (sound in listOf("ルルル", "プルルル", "ガタガタ", "ドドドッ", "ゴゴゴォ")) assertTrue(sound, SoundEffect.repeats(sound))
        for (name in listOf("トム", "ミミ", "メアリー", "バーバラ", "ジョン・スミス")) assertFalse(name, SoundEffect.repeats(name))
    }

    @Test
    fun `a bubble that only repeats a sound is a drawn sound`() {
        for (sound in listOf("チューチュー", "ドキドキ", "ガタガタッ！", "ゴシゴシゴシ")) assertTrue(sound, SoundEffect.isDrawnSound(sound))
        for (text in listOf("ドキドキする", "わくわく", "ドア", "パパ", "", "チューリップ")) assertFalse(text, SoundEffect.isDrawnSound(text))
    }
}
