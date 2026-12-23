package com.dodo.camera;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dodo.common.InvalidInputException;
import com.dodo.vehicle.PlateNumber;
import java.io.IOException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;

/** The pictures are drawn, not photographed, and named after the plate in them. */
class PlateReaderTest {

    private static PlateReader reader;

    @BeforeAll
    static void start() {
        reader = new PlateReader();
    }

    @AfterAll
    static void stop() {
        reader.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {"CB1234AB", "PB7788KM", "C4052TX", "EB0808HH", "BT9316XA"})
    void readsThePlate(String plate) throws IOException {
        assertThat(reader.read(picture(plate))).map(PlateReading::plate).contains(new PlateNumber(plate));
    }

    @Test
    void findsNothingWithoutAPlate() throws IOException {
        assertThat(reader.read(picture("no-plate"))).isEmpty();
    }

    @Test
    void refusesWhatIsNotAPicture() {
        assertThatThrownBy(() -> reader.read(new byte[] {1, 2, 3})).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> reader.read(new byte[0])).isInstanceOf(InvalidInputException.class);
    }

    private static byte[] picture(String name) throws IOException {
        return new ClassPathResource("camera/" + name + ".jpg").getContentAsByteArray();
    }
}
