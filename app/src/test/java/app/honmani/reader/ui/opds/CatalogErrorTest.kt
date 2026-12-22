package app.honmani.reader.ui.opds

import app.honmani.reader.data.opds.OpdsException
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.catalog_change_login
import app.honmani.reader.sharedui.resources.catalog_edit_server
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogErrorTest {
    @Test
    fun errorsAChangedAddressOrLoginCanFix_offerTheServerSettings() {
        val offered = OpdsException.Reason.entries.associateWith(::catalogErrorEditAction).filterValues { it != null }
        assertEquals(
            mapOf(
                OpdsException.Reason.UNAUTHORIZED to Res.string.catalog_change_login,
                OpdsException.Reason.NOT_A_CATALOGUE to Res.string.catalog_edit_server,
                OpdsException.Reason.CERTIFICATE to Res.string.catalog_edit_server,
                OpdsException.Reason.HTTP_ONLY to Res.string.catalog_edit_server,
            ),
            offered,
        )
    }
}
