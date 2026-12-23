package com.dodo.camera;

import static org.bytedeco.opencv.global.opencv_core.BORDER_CONSTANT;
import static org.bytedeco.opencv.global.opencv_core.CV_8UC1;
import static org.bytedeco.opencv.global.opencv_core.NORM_MINMAX;
import static org.bytedeco.opencv.global.opencv_core.normalize;
import static org.bytedeco.opencv.global.opencv_imgproc.ADAPTIVE_THRESH_MEAN_C;
import static org.bytedeco.opencv.global.opencv_imgproc.CHAIN_APPROX_SIMPLE;
import static org.bytedeco.opencv.global.opencv_imgproc.COLOR_BGR2GRAY;
import static org.bytedeco.opencv.global.opencv_imgproc.INTER_AREA;
import static org.bytedeco.opencv.global.opencv_imgproc.INTER_CUBIC;
import static org.bytedeco.opencv.global.opencv_imgproc.RETR_LIST;
import static org.bytedeco.opencv.global.opencv_imgproc.THRESH_BINARY_INV;
import static org.bytedeco.opencv.global.opencv_imgproc.THRESH_OTSU;
import static org.bytedeco.opencv.global.opencv_imgproc.THRESH_TRUNC;
import static org.bytedeco.opencv.global.opencv_imgproc.adaptiveThreshold;
import static org.bytedeco.opencv.global.opencv_imgproc.boundingRect;
import static org.bytedeco.opencv.global.opencv_imgproc.cvtColor;
import static org.bytedeco.opencv.global.opencv_imgproc.findContours;
import static org.bytedeco.opencv.global.opencv_imgproc.getRotationMatrix2D;
import static org.bytedeco.opencv.global.opencv_imgproc.resize;
import static org.bytedeco.opencv.global.opencv_imgproc.threshold;
import static org.bytedeco.opencv.global.opencv_imgproc.warpAffine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.bytedeco.javacpp.indexer.DoubleIndexer;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.MatVector;
import org.bytedeco.opencv.opencv_core.Point2f;
import org.bytedeco.opencv.opencv_core.Rect;
import org.bytedeco.opencv.opencv_core.Scalar;
import org.bytedeco.opencv.opencv_core.Size;

/** Finds rows of dark characters on a light background and cleans them until only the characters are left. */
final class PlateFinder {

    private static final int WORKING_WIDTH = 1280;
    /** Small pictures are enlarged, so that thin gaps between a character and the frame are not lost. */
    private static final double MAX_ENLARGEMENT = 2.5;
    private static final int MAX_CANDIDATES = 12;
    /** Each row is drawn in two sizes and two degrees of contrast, because no single one is read best every time. */
    private static final int SOFT_LINE_HEIGHT = 96;
    private static final int SHARP_LINE_HEIGHT = 64;
    private static final int MIN_CHARACTERS = 5;
    private static final int MAX_CHARACTERS = 9;
    private static final int MIN_CHARACTER_HEIGHT = 11;
    private static final double MAX_SLOPE = 0.4;
    /** The neighbourhood each pixel is compared with. Two sizes cover near and distant cars. */
    private static final int[] NEIGHBOURHOODS = {19, 35, 61};
    /** How much darker than its neighbourhood ink must be. */
    private static final int[] CONTRASTS = {6, 14};

    private PlateFinder() {
    }

    /** @return black characters on white, several pictures for each candidate, prepared only when they are needed */
    static Stream<Mat> find(Mat picture) {
        Mat gray = toGray(picture);
        List<Row> rows = new ArrayList<>();
        for (int neighbourhood : NEIGHBOURHOODS) {
            for (int contrast : CONTRASTS) {
                Mat ink = new Mat();
                adaptiveThreshold(gray, ink, 255, ADAPTIVE_THRESH_MEAN_C, THRESH_BINARY_INV, neighbourhood, contrast);
                rows.addAll(rowsOf(characterBoxes(ink)));
            }
        }
        return rows.stream()
                .sorted(Comparator.comparingInt(Row::height).reversed())
                .limit(MAX_CANDIDATES)
                .flatMap(row -> Stream.<Supplier<Mat>>of(
                        () -> straighten(onlyCharacters(gray, row, false), row, SOFT_LINE_HEIGHT),
                        () -> straighten(onlyCharacters(gray, row, true), row, SHARP_LINE_HEIGHT)))
                .map(Supplier::get);
    }

    private static Mat toGray(Mat picture) {
        Mat gray = new Mat();
        if (picture.channels() == 1) {
            picture.copyTo(gray);
        } else {
            cvtColor(picture, gray, COLOR_BGR2GRAY);
        }
        double scale = Math.min(MAX_ENLARGEMENT, (double) WORKING_WIDTH / gray.cols());
        Mat scaled = new Mat();
        resize(gray, scaled, new Size(), scale, scale, scale < 1 ? INTER_AREA : INTER_CUBIC);
        return scaled;
    }

    /** Boxes around shapes with the proportions of a character, without the holes inside characters. */
    private static List<Box> characterBoxes(Mat ink) {
        MatVector shapes = new MatVector();
        findContours(ink, shapes, new Mat(), RETR_LIST, CHAIN_APPROX_SIMPLE);
        List<Box> boxes = new ArrayList<>();
        for (Mat shape : shapes.get()) {
            Rect rect = boundingRect(shape);
            Box box = new Box(rect.x(), rect.y(), rect.width(), rect.height());
            double aspect = (double) box.width / box.height;
            if (box.height >= MIN_CHARACTER_HEIGHT && box.height <= ink.rows() / 3 && aspect >= 0.1 && aspect <= 1.6) {
                boxes.add(box);
            }
        }
        return boxes.stream()
                .filter(box -> boxes.stream().noneMatch(other -> other != box && other.surrounds(box)))
                .distinct()
                .sorted(Comparator.comparingInt(Box::x))
                .toList();
    }

    /** Joins boxes that stand next to each other and have about the same height. */
    private static List<Row> rowsOf(List<Box> boxes) {
        List<List<Box>> rows = new ArrayList<>();
        for (Box box : boxes) {
            rows.stream()
                    .filter(row -> row.getLast().isFollowedBy(box))
                    .min(Comparator.comparingInt(row -> box.x - row.getLast().right()))
                    .ifPresentOrElse(row -> row.add(box), () -> rows.add(new ArrayList<>(List.of(box))));
        }
        return rows.stream()
                .filter(row -> row.size() >= MIN_CHARACTERS && row.size() <= MAX_CHARACTERS)
                .map(Row::new)
                .filter(row -> Math.abs(row.slope()) <= MAX_SLOPE)
                .toList();
    }

    /** Cuts the row out, turned level and scaled to a fixed height. */
    private static Mat straighten(Mat gray, Row row, int lineHeight) {
        double scale = lineHeight * 0.65 / row.height();
        double angle = Math.toDegrees(Math.atan(row.slope()));
        int columns = (int) Math.round((row.length() + row.height()) * scale);
        Mat turn = getRotationMatrix2D(new Point2f((float) row.centerX(), (float) row.centerY()), angle, scale);
        try (DoubleIndexer shift = turn.createIndexer()) {
            shift.put(0, 2, shift.get(0, 2) + columns / 2.0 - row.centerX());
            shift.put(1, 2, shift.get(1, 2) + lineHeight / 2.0 - row.centerY());
        }
        Mat line = new Mat();
        warpAffine(gray, line, turn, new Size(columns, lineHeight), INTER_CUBIC, BORDER_CONSTANT, new Scalar(255));
        return line;
    }

    /** Paints everything except the characters white: the frame, the blue strip, screws and shadows. */
    private static Mat onlyCharacters(Mat gray, Row row, boolean sharp) {
        Mat clean = new Mat(gray.rows(), gray.cols(), CV_8UC1, new Scalar(255));
        for (Box character : row.boxes()) {
            int margin = Math.max(1, row.height() / 20);
            int left = Math.max(0, character.x - margin);
            int top = Math.max(0, character.y - margin);
            Rect area = new Rect(left, top,
                    Math.min(gray.cols(), character.right() + margin) - left,
                    Math.min(gray.rows(), character.y + character.height + margin) - top);
            Mat pixels = new Mat();
            new Mat(gray, area).copyTo(pixels);
            if (sharp) {
                // Everything lighter than the ink becomes equally white.
                threshold(pixels, pixels, 0, 255, THRESH_TRUNC | THRESH_OTSU);
            }
            normalize(pixels, pixels, 0, 255, NORM_MINMAX, -1, null);
            pixels.copyTo(new Mat(clean, area));
        }
        return clean;
    }

    private static int medianHeight(List<Box> boxes) {
        return boxes.isEmpty() ? 0 : boxes.stream().mapToInt(Box::height).sorted().toArray()[boxes.size() / 2];
    }

    private record Box(int x, int y, int width, int height) {

        int right() {
            return x + width;
        }

        double centerX() {
            return x + width / 2.0;
        }

        double centerY() {
            return y + height / 2.0;
        }

        boolean surrounds(Box other) {
            return x <= other.x && y <= other.y && right() >= other.right()
                    && y + height >= other.y + other.height && !equals(other);
        }

        boolean isFollowedBy(Box next) {
            double tallest = Math.max(height, next.height);
            double gap = next.x - right();
            return Math.abs(height - next.height) <= tallest * 0.25
                    && gap > -tallest * 0.2 && gap <= tallest * 1.2
                    && Math.abs(centerY() - next.centerY()) <= Math.max(2, (next.centerX() - centerX()) * MAX_SLOPE);
        }
    }

    private record Row(List<Box> boxes) {

        int height() {
            return medianHeight(boxes);
        }

        double centerX() {
            return (boxes.getFirst().x + boxes.getLast().right()) / 2.0;
        }

        double centerY() {
            double middle = boxes.stream().mapToDouble(Box::centerX).average().orElseThrow();
            return meanY() + slope() * (centerX() - middle);
        }

        double length() {
            return Math.hypot(1, slope()) * (boxes.getLast().right() - boxes.getFirst().x);
        }

        /** Slope of the straight line that passes closest to all characters. */
        double slope() {
            double middle = boxes.stream().mapToDouble(Box::centerX).average().orElseThrow();
            double covariance = boxes.stream()
                    .mapToDouble(box -> (box.centerX() - middle) * (box.centerY() - meanY())).sum();
            double variance = boxes.stream().mapToDouble(box -> Math.pow(box.centerX() - middle, 2)).sum();
            return covariance / variance;
        }

        private double meanY() {
            return boxes.stream().mapToDouble(Box::centerY).average().orElseThrow();
        }
    }
}
