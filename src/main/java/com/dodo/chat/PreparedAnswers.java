package com.dodo.chat;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Answers the common questions without Claude: when there is no key, no connection or no budget left. */
@Component
class PreparedAnswers {

    private static final String UNKNOWN = "На това не мога да отговоря. Мога да ти кажа за свободните места, цените, "
            + "резервациите, абонаментите и как работят входът и изходът. За друго питай оператора на паркинга.";

    private final LotTexts lots;
    /** The first topic with a matching word wins, so the narrower ones come first. */
    private final List<Topic> topics;

    PreparedAnswers(LotTexts lots) {
        this.lots = lots;
        topics = List.of(
                topic("Аз не виждам коли, номера и посещения. Своята кола виждаш в приложението за шофьори на /app/, "
                        + "а ако нямаш профил, операторът ще ти направи.",
                        "моята кола", "колата ми", "моя номер", "номерът ми", "къде е кола", "чия", "профил",
                        "регистр", "my car", "account"),
                topic("Място се резервира в приложението за шофьори на /app/ или при оператора. Пази се от 15 "
                        + "минути преди началото до 30 минути след него.",
                        "резерв", "запаз", "reserv", "book"),
                topic("Абонаментите са месечни и важат за един паркинг, за по една кола наведнъж. Записва ги "
                        + "операторът, той ще ти каже и цената.",
                        "абонамент", "месеч", "subscri", "monthly"),
                topic("Ако камерата сбърка номера, dodo търси най-близкия сред колите вътре, а при съмнение решава "
                        + "операторът. Ако е платил грешният шофьор, надплатеното се връща. За един престой никой не "
                        + "плаща два пъти.",
                        "сбърк", "греш", "два пъти", "двойно", "възстанов", "върн", "wrong", "refund", "mistake"),
                topic(() -> orNoLots(lots.prices()) + "\nВажи цената от момента на влизане.",
                        "цен", "струва", "тариф", "плащ", "плат", "евро", "price", "cost", "how much", "pay"),
                topic(() -> orNoLots(lots.freeSpots()),
                        "свобод", "място", "места", "пълен", "пълно", "заряд", "електр", "адрес", "къде", "free",
                        "spot", "charg", "where"),
                topic("Камерата прочита номера, бариерата се вдига и получаваш свободно място. На изхода номерът се "
                        + "чете пак, сумата се плаща и пътят е свободен. Няма билетче.",
                        "как ", "работи", "камер", "билет", "вход", "изход", "влиз", "излиз", "бариер", "how",
                        "ticket", "camera"));
    }

    String to(String question) {
        String words = question.toLowerCase(Locale.ROOT);
        return topics.stream()
                .filter(topic -> topic.words().stream().anyMatch(words::contains))
                .findFirst()
                .map(topic -> topic.answer().get())
                .orElse(UNKNOWN);
    }

    private static String orNoLots(String text) {
        return text.isEmpty() ? "Още няма добавени паркинги." : text;
    }

    private static Topic topic(String answer, String... words) {
        return topic(() -> answer, words);
    }

    private static Topic topic(Supplier<String> answer, String... words) {
        return new Topic(answer, Stream.of(words).toList());
    }

    private record Topic(Supplier<String> answer, List<String> words) {
    }
}
