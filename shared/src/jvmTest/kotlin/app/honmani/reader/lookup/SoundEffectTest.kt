package app.honmani.reader.lookup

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
}
