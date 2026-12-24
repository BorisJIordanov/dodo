package com.dodo.driver

import org.junit.Assert.assertEquals
import org.junit.Test

class AddressTest {

    @Test
    fun acceptsWhatPeopleType() {
        assertEquals(Address.Good("https://dodo.example"), readAddress(" dodo.example "))
        assertEquals(Address.Good("https://dodo.example"), readAddress("https://dodo.example/app/"))
        assertEquals(Address.Good("http://192.168.1.20:8080"), readAddress("192.168.1.20:8080"))
        assertEquals(Address.Good("http://10.0.2.2:8080"), readAddress("http://10.0.2.2:8080/"))
    }

    @Test
    fun passwordsDoNotTravelUnprotected() {
        assertEquals(Address.NeedsHttps, readAddress("http://dodo.example"))
        assertEquals(Address.NeedsHttps, readAddress("http://192.168.1.20.example"))
        assertEquals(Address.NeedsHttps, readAddress("http://172.32.0.1"))
    }

    @Test
    fun refusesNonsense() {
        listOf("", "  ", "do do", "ftp://dodo.example", "https://").forEach {
            assertEquals(it, Address.Wrong, readAddress(it))
        }
    }
}
