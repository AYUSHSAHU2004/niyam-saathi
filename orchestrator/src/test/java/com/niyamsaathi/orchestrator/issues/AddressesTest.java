package com.niyamsaathi.orchestrator.issues;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Made-up addresses only. */
class AddressesTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // the same place, written differently
            "H.No. 12, Gandhi Rd, Kota 324001 | House 12, Gandhi Road, Kota - 324 001 | SAME",
            "12 Gandhi Road Kota | 12, GANDHI ROAD, KOTA. | SAME",
            // another PIN code is another place
            "12 Gandhi Road, Kota 324001 | 12 Gandhi Road, Kota 324009 | DIFFERENT",
            // little in common
            "Flat 4, Lake View Apartments, Bhopal | Shop 9, Station Market, Indore | DIFFERENT",
            // close, but not clearly the same: ask
            "12 Gandhi Road, Kota | 12 Gandhi Road, Near Bus Stand, Kota | UNSURE",
            "Shop 3, Main Bazaar, Ajmer 305001 | Shop 5, Main Bazaar, Ajmer 305001 | UNSURE"})
    void comparesAddresses(String first, String second, Addresses.Match expected) {
        assertThat(Addresses.compare(first, second)).isEqualTo(expected);
        assertThat(Addresses.compare(second, first)).isEqualTo(expected);
    }
}
