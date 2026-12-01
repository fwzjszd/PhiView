package com.phigros.query.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TapTapLoginClientTest {

    @Test
    fun `mac authorization follows tap sdk signing rules`() {
        val header = macAuthorization(
            url = "https://open.tapapis.cn/account/profile/v1?client_id=rAK3FfdieFob2Nn8Am",
            method = "GET",
            keyId = "kid123",
            macKey = "secret",
            time = "1700000000",
            nonce = "abcdefghijklmnop",
        )
        assertEquals(
            """MAC id="kid123", ts="1700000000", nonce="abcdefghijklmnop", mac="JLps5G7p2hVnEdIG16tD2Npy1UM="""",
            header,
        )
    }

    @Test
    fun `mac authorization honours explicit https port`() {
        val header = macAuthorization(
            url = "https://open.tapapis.cn:443/account/profile/v1?client_id=rAK3FfdieFob2Nn8Am",
            method = "GET",
            keyId = "kid123",
            macKey = "secret",
            time = "1700000000",
            nonce = "abcdefghijklmnop",
        )
        assertEquals(
            """MAC id="kid123", ts="1700000000", nonce="abcdefghijklmnop", mac="JLps5G7p2hVnEdIG16tD2Npy1UM="""",
            header,
        )
    }
}
