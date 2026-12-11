package com.spacegame.client.profile;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Tableau des missions du moment. Les missions sont tirées de façon déterministe à partir de la date :
 * tout le monde a les mêmes missions le même jour, et elles changent à minuit (quotidiennes, en ligne)
 * ou le lundi (hebdomadaires).
 */
public final class MissionBoard {

    private static final List<Mission> DAILY_POOL = List.of(
            new Mission("d-rocks-30", Mission.Category.DAILY, "Détruire 30 rochers", Stat.ROCKS, 30, 80),
            new Mission("d-rocks-70", Mission.Category.DAILY, "Détruire 70 rochers", Stat.ROCKS, 70, 140),
            new Mission("d-pirates-3", Mission.Category.DAILY, "Abattre 3 pirates", Stat.PIRATES, 3, 120),
            new Mission("d-dist-40k", Mission.Category.DAILY, "Parcourir 40 000 km", Stat.DISTANCE, 40_000, 90),
            new Mission("d-regions-3", Mission.Category.DAILY, "Explorer 3 régions", Stat.REGIONS, 3, 100),
            new Mission("d-score-1500", Mission.Category.DAILY, "Marquer 1 500 points", Stat.SCORE, 1500, 100),
            new Mission("d-tp-10", Mission.Category.DAILY, "Se téléporter 10 fois", Stat.TELEPORTS, 10, 60),
            new Mission("d-games-2", Mission.Category.DAILY, "Jouer 2 parties", Stat.GAMES, 2, 60),
            new Mission("d-diff-3", Mission.Category.DAILY, "Atteindre une région de difficulté 3", Stat.MAX_DIFFICULTY, 3, 90),
            new Mission("d-creatures-10", Mission.Category.DAILY, "Abattre 10 créatures", Stat.CREATURES, 10, 110),
            new Mission("d-elite-2", Mission.Category.DAILY, "Abattre 2 créatures de classe B ou plus",
                    Stat.ELITE_CREATURES, 2, 160),
            new Mission("d-bounty-1", Mission.Category.DAILY, "Remporter 1 prime de la carte", Stat.BOUNTIES, 1, 150),
            new Mission("d-relic-2", Mission.Category.DAILY, "Récupérer 2 reliques", Stat.RELICS, 2, 120),
            new Mission("d-raid-3", Mission.Category.DAILY, "Remporter 3 combats en zone de raid", Stat.RAID_KILLS, 3, 140),
            new Mission("d-capture-1", Mission.Category.DAILY, "Conquérir 1 secteur", Stat.CAPTURES, 1, 180),
            new Mission("d-items-3", Mission.Category.DAILY, "Utiliser 3 objets de l'inventaire", Stat.ITEMS_USED, 3, 80),
            new Mission("d-heals-3", Mission.Category.DAILY, "Ramasser 3 orbes de soin", Stat.HEALS, 3, 70));

    private static final List<Mission> WEEKLY_POOL = List.of(
            new Mission("w-rocks-400", Mission.Category.WEEKLY, "Détruire 400 rochers", Stat.ROCKS, 400, 450),
            new Mission("w-pirates-25", Mission.Category.WEEKLY, "Abattre 25 pirates", Stat.PIRATES, 25, 550),
            new Mission("w-dist-400k", Mission.Category.WEEKLY, "Parcourir 400 000 km", Stat.DISTANCE, 400_000, 450),
            new Mission("w-regions-20", Mission.Category.WEEKLY, "Explorer 20 régions", Stat.REGIONS, 20, 500),
            new Mission("w-diff-6", Mission.Category.WEEKLY, "Atteindre une région de difficulté 6", Stat.MAX_DIFFICULTY, 6, 600),
            new Mission("w-score-15k", Mission.Category.WEEKLY, "Marquer 15 000 points", Stat.SCORE, 15_000, 450),
            new Mission("w-games-10", Mission.Category.WEEKLY, "Jouer 10 parties", Stat.GAMES, 10, 300),
            new Mission("w-creatures-80", Mission.Category.WEEKLY, "Abattre 80 créatures", Stat.CREATURES, 80, 500),
            new Mission("w-elite-10", Mission.Category.WEEKLY, "Abattre 10 créatures de classe B ou plus",
                    Stat.ELITE_CREATURES, 10, 650),
            new Mission("w-bounty-5", Mission.Category.WEEKLY, "Remporter 5 primes", Stat.BOUNTIES, 5, 750),
            new Mission("w-relic-8", Mission.Category.WEEKLY, "Récupérer 8 reliques", Stat.RELICS, 8, 500),
            new Mission("w-raid-20", Mission.Category.WEEKLY, "Remporter 20 combats en zone de raid", Stat.RAID_KILLS,
                    20, 600),
            new Mission("w-capture-4", Mission.Category.WEEKLY, "Conquérir 4 secteurs", Stat.CAPTURES, 4, 750));

    private static final List<Mission> ONLINE_POOL = List.of(
            new Mission("o-games-1", Mission.Category.ONLINE, "Jouer 1 partie en ligne", Stat.ONLINE_GAMES, 1, 100),
            new Mission("o-games-3", Mission.Category.ONLINE, "Jouer 3 parties en ligne", Stat.ONLINE_GAMES, 3, 220),
            new Mission("o-kills-3", Mission.Category.ONLINE, "Abattre 3 joueurs en ligne", Stat.ONLINE_KILLS, 3, 200),
            new Mission("o-rocks-40", Mission.Category.ONLINE, "Détruire 40 rochers en ligne", Stat.ONLINE_ROCKS, 40, 150),
            new Mission("o-score-2k", Mission.Category.ONLINE, "Marquer 2 000 points en ligne", Stat.ONLINE_SCORE, 2000, 180),
            new Mission("o-raid-3", Mission.Category.ONLINE, "Remporter 3 combats en zone de raid en ligne",
                    Stat.ONLINE_RAID_KILLS, 3, 250));

    private MissionBoard() {
    }

    /** Clé de la période quotidienne, ex. « 2026-12-11 ». */
    public static String dayKey(LocalDate date) {
        return date.toString();
    }

    /** Clé de la période hebdomadaire ISO, ex. « 2026-W50 ». */
    public static String weekKey(LocalDate date) {
        return date.get(IsoFields.WEEK_BASED_YEAR) + "-W" + date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    /** Missions actives d'une catégorie à une date donnée. */
    public static List<Mission> missions(Mission.Category category, LocalDate date) {
        return switch (category) {
            case DAILY -> pick(DAILY_POOL, 3, date.toEpochDay() * 31 + 1);
            case WEEKLY -> pick(WEEKLY_POOL, 3, weekKey(date).hashCode() * 31L + 2);
            case ONLINE -> pick(ONLINE_POOL, 2, date.toEpochDay() * 31 + 3);
        };
    }

    /** Toutes les missions actives (quotidiennes, hebdomadaires, en ligne). */
    public static List<Mission> all(LocalDate date) {
        List<Mission> list = new ArrayList<>();
        for (Mission.Category c : Mission.Category.values()) {
            list.addAll(missions(c, date));
        }
        return list;
    }

    private static List<Mission> pick(List<Mission> pool, int count, long seed) {
        List<Mission> copy = new ArrayList<>(pool);
        Collections.shuffle(copy, new Random(seed));
        List<Mission> chosen = new ArrayList<>(copy.subList(0, Math.min(count, copy.size())));
        chosen.sort((a, b) -> Integer.compare(a.reward(), b.reward()));
        return chosen;
    }
}
