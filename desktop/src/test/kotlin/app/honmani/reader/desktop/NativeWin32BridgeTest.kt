package app.honmani.reader.desktop

import java.io.File
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Test

/** The names on both sides of the bridge, which otherwise only meet on Windows. */
class NativeWin32BridgeTest {
    private val cpp = File("native/honmani_win32.cpp").readText()
    private val methods = NativeWin32Bridge::class.java.declaredMethods.toList()

    @Test
    fun everyNativeFunctionHasItsNameInTheDll() {
        val exported = Regex("""Java_app_honmani_reader_desktop_NativeWin32Bridge_(\w+)\(""").findAll(cpp).map { it.groupValues[1] }.toSet()
        assertEquals(exported.sorted(), methods.filter { Modifier.isNative(it.modifiers) }.map { it.name }.sorted())
    }

    @Test
    fun everyCallbackOfTheDllExists() {
        val wanted = Regex("""GetStaticMethodID\(g_bridgeClass, "(\w+)", "([^"]+)"\)""").findAll(cpp).map { it.groupValues[1] + it.groupValues[2] }.toList()
        val present = methods.filter { Modifier.isStatic(it.modifiers) }.map { it.name + descriptor(it) }
        assertEquals(emptyList<String>(), wanted - present.toSet())
        assertEquals(11, wanted.size)
    }

    private fun descriptor(method: Method) =
        method.parameterTypes.joinToString("", "(", ")") { it.descriptorString() } + method.returnType.descriptorString()
}
