package com.dodo.camera;

import com.dodo.common.InvalidInputException;
import com.dodo.vehicle.PlateNumber;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    private static final int HIGH_CONFIDENCE = 80;
    private static final int AGREEING_READINGS = 3;
    /** After this many equal readings the rest are not needed. */
    private static final int ENOUGH_READINGS = 5;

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
            // The same plate is found and read several times. The text on which most readings agree wins.
            Map<PlateNumber, List<PlateReading>> byPlate = new HashMap<>();
            Iterator<Mat> lines = PlateFinder.find(picture).iterator();
            boolean agreed = false;
            while (lines.hasNext() && !agreed) {
                Optional<PlateReading> reading = readLine(lines.next());
                if (reading.isPresent()) {
                    List<PlateReading> same = byPlate.computeIfAbsent(reading.get().plate(), plate -> new ArrayList<>());
                    same.add(reading.get());
                    agreed = same.size() == ENOUGH_READINGS;
                }
            }
            return byPlate.values().stream()
                    .filter(PlateReader::isCertain)
                    .max(Comparator.comparingInt(same -> same.stream().mapToInt(PlateReading::confidence).sum()))
                    .flatMap(same -> same.stream().max(Comparator.comparingInt(PlateReading::confidence)));
        }
    }

    private Optional<PlateReading> readLine(Mat line) {
        ocr.SetImage(line.data(), line.cols(), line.rows(), 1, (int) line.step());
        ocr.SetSourceResolution(300);
        String text;
        try (BytePointer result = ocr.GetUTF8Text()) {
            text = result == null ? "" : result.getString()
                    .replaceAll("[l|]", "I")
                    .toUpperCase(Locale.ROOT)
                    .replaceAll("[^A-Z0-9]", "");
        }
        int confidence = ocr.MeanTextConf();
        return PlateFormat.bulgarian(text)
                .or(() -> Optional.of(text).filter(PlateReader::looksForeign))
                .filter(plate -> confidence >= MIN_CONFIDENCE)
                .map(plate -> new PlateReading(new PlateNumber(plate), confidence));
    }

    private static boolean looksForeign(String text) {
        return FOREIGN.matcher(text).matches() && !CUT_OFF.matcher(text).matches();
    }

    /** Plates from other countries have no known format to check against, so there has to be more proof. */
    private static boolean isCertain(List<PlateReading> same) {
        return PlateFormat.bulgarian(same.getFirst().plate().value()).isPresent()
                || same.size() >= AGREEING_READINGS
                || same.stream().anyMatch(reading -> reading.confidence() >= HIGH_CONFIDENCE);
    }

    /** A camera may still be reading while the application shuts down. */
    @PreDestroy
    synchronized void close() {
        closed = true;
        ocr.End();
        ocr.close();
    }
}
