package com.dodo.camera;

import com.dodo.common.InvalidInputException;
import com.dodo.vehicle.PlateNumber;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.PointerScope;
import org.bytedeco.opencv.global.opencv_imgcodecs;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.tesseract.TessBaseAPI;
import org.bytedeco.tesseract.global.tesseract;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Reads the number plate in a picture. */
@Component
public class PlateReader {

    private static final int MIN_CONFIDENCE = 50;
    /** Plates from other countries have no known format to check against, so the reader must be surer. */
    private static final int MIN_FOREIGN_CONFIDENCE = 80;

    private static final Pattern FOREIGN = Pattern.compile("(?=.*[A-Z])(?=.*[0-9].*[0-9])[A-Z0-9]{5,8}");
    /** A Bulgarian plate whose last letters were not seen. */
    private static final Pattern CUT_OFF = Pattern.compile("[A-Z]{1,2}[0-9]{4}");

    private final TessBaseAPI ocr = new TessBaseAPI();
    private boolean closed;

    PlateReader() {
        byte[] model;
        try {
            model = new ClassPathResource("tessdata/eng.traineddata").getContentAsByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        try (BytePointer data = new BytePointer(model); BytePointer language = new BytePointer("eng")) {
            int failed = ocr.Init(data, model.length, language, tesseract.OEM_LSTM_ONLY,
                    (BytePointer) null, 0, null, null, false, null);
            if (failed != 0) {
                throw new IllegalStateException("Cannot start the text reader");
            }
        }
        ocr.SetPageSegMode(tesseract.PSM_SINGLE_LINE);
    }

    /** @param image the content of a picture file, for example JPEG or PNG */
    public Optional<PlateReading> read(byte[] image) {
        if (image.length == 0) {
            throw new InvalidInputException("The picture is empty");
        }
        try (PointerScope memory = new PointerScope()) {
            Mat picture = opencv_imgcodecs.imdecode(new Mat(image), opencv_imgcodecs.IMREAD_COLOR);
            if (picture.empty()) {
                throw new InvalidInputException("This is not a picture");
            }
            return read(picture);
        }
    }

    /** Synchronized because the text reader handles one picture at a time. */
    synchronized Optional<PlateReading> read(Mat picture) {
        if (closed) {
            return Optional.empty();
        }
        // Frees all native memory taken here, instead of waiting for the garbage collector.
        try (PointerScope memory = new PointerScope()) {
            return PlateFinder.find(picture).stream()
                    .map(this::readLine)
                    .flatMap(Optional::stream)
                    .max(Comparator.comparingInt(PlateReading::confidence));
        }
    }

    private Optional<PlateReading> readLine(Mat line) {
        ocr.SetImage(line.data(), line.cols(), line.rows(), 1, (int) line.step());
        ocr.SetSourceResolution(300);
        String text;
        try (BytePointer result = ocr.GetUTF8Text()) {
            text = result == null ? "" : result.getString().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        }
        int confidence = ocr.MeanTextConf();
        Optional<String> bulgarian = PlateFormat.bulgarian(text);
        if (bulgarian.isPresent()) {
            return confidence >= MIN_CONFIDENCE
                    ? Optional.of(new PlateReading(new PlateNumber(bulgarian.get()), confidence))
                    : Optional.empty();
        }
        return FOREIGN.matcher(text).matches() && !CUT_OFF.matcher(text).matches() && confidence >= MIN_FOREIGN_CONFIDENCE
                ? Optional.of(new PlateReading(new PlateNumber(text), confidence))
                : Optional.empty();
    }

    /** A camera may still be reading while the application shuts down. */
    @PreDestroy
    synchronized void close() {
        closed = true;
        ocr.End();
        ocr.close();
    }
}
