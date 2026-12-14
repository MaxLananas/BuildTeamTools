package net.buildtheearth.buildteamtools.modules.navigation.components.warps.search;

import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.Warp;
import net.buildtheearth.buildteamtools.modules.network.model.BuildTeam;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** An index over warp names, translations, labels, groups, addresses and geodata. */
public final class WarpSearch {
    public enum GeoFilter { ANY, GEOCODED, MINECRAFT }

    public record Options(String teamId, boolean highlightsOnly, GeoFilter geoFilter) {
        public static Options all() {
            return new Options(null, false, GeoFilter.ANY);
        }
    }

    private enum Field {
        NAME(100), TRANSLATION(90), LABEL(75), GROUP(55), ADDRESS(45), GEO(40), DESCRIPTION(25), TEAM(20);

        private final int weight;

        Field(int weight) {
            this.weight = weight;
        }
    }

    private record Hit(Warp warp, String language) { }

    private final List<Warp> warps;
    private final Map<Field, Map<String, List<Hit>>> indexes = new EnumMap<>(Field.class);

    public WarpSearch(List<BuildTeam> teams) {
        for (Field field : Field.values()) indexes.put(field, new HashMap<>());
        List<Warp> all = new ArrayList<>();
        for (BuildTeam team : teams) {
            for (var group : team.getWarpGroups()) {
                for (Warp warp : group.getWarps()) {
                    if (warp.getId() == null || warp.getName() == null || warp.getWarpGroup() == null) continue;
                    all.add(warp);
                    add(Field.NAME, warp, warp.getName(), null);
                    add(Field.GROUP, warp, group.getName(), null);
                    add(Field.ADDRESS, warp, warp.getAddress(), null);
                    add(Field.DESCRIPTION, warp, warp.getDescription(), null);
                    add(Field.GEO, warp, warp.getCountryCode(), null);
                    if (warp.getCoordinate() != null) {
                        add(Field.GEO, warp, warp.getCoordinate().latitude() + " "
                                + warp.getCoordinate().longitude(), null);
                    }
                    add(Field.GEO, warp, warp.getWorldName(), null);
                    add(Field.TEAM, warp, team.getBlankName(), null);
                    add(Field.TEAM, warp, team.getTag(), null);
                    for (String label : warp.getLabels()) add(Field.LABEL, warp, label, null);
                    warp.getTranslations().forEach((language, name) ->
                            add(Field.TRANSLATION, warp, name, language));
                }
            }
        }
        this.warps = List.copyOf(all);
    }

    /**
     * Words are ANDed across all fields. Filters: label:, group:, geo:, world:,
     * team:, lang:, highlight:true and type:geocoded|minecraft. Quote values with spaces.
     */
    public List<Warp> search(String input, Options options) {
        Query query = parse(input == null ? "" : input);
        Map<Warp, Integer> scores = new HashMap<>();
        for (Warp warp : warps) scores.put(warp, 0);

        for (String term : query.terms()) {
            Map<Warp, Integer> matches = new HashMap<>();
            for (var field : indexes.entrySet()) {
                for (var indexed : field.getValue().entrySet()) {
                    int quality = matchQuality(term, indexed.getKey());
                    if (quality == 0) continue;
                    for (Hit hit : indexed.getValue()) {
                        if (hit.language() != null && !query.language().isBlank()
                                && !hit.language().equalsIgnoreCase(query.language())) continue;
                        matches.merge(hit.warp(), field.getKey().weight + quality, Math::max);
                    }
                }
            }
            scores.keySet().retainAll(matches.keySet());
            scores.replaceAll((warp, score) -> score + matches.get(warp));
            if (scores.isEmpty()) return List.of();
        }

        scores.keySet().removeIf(warp -> !matchesFilters(warp, query, options));
        return scores.keySet().stream()
                .sorted(Comparator.<Warp>comparingInt(scores::get).reversed()
                        .thenComparingInt(Warp::getSortIndex)
                        .thenComparing(Comparator.comparing(Warp::isHighlight).reversed())
                        .thenComparing(warp -> normalize(warp.getName()))
                        .thenComparing(warp -> warp.getId().toString()))
                .toList();
    }

    private boolean matchesFilters(Warp warp, Query query, Options options) {
        if (options.teamId() != null && !options.teamId().equals(warp.getWarpGroup().getBuildTeam().getID())) return false;
        if ((options.highlightsOnly() || query.highlight()) && !warp.isHighlight()) return false;
        GeoFilter type = query.geoFilter() == GeoFilter.ANY ? options.geoFilter() : query.geoFilter();
        if (type == GeoFilter.GEOCODED && warp.getCoordinate() == null) return false;
        if (type == GeoFilter.MINECRAFT && !warp.hasMinecraftCoordinates()) return false;
        if (!contains(warp.getWarpGroup().getName(), query.group())) return false;
        if (!contains(warp.getWorldName(), query.world())) return false;
        BuildTeam team = warp.getWarpGroup().getBuildTeam();
        if (!contains(team.getTag(), query.team()) && !contains(team.getBlankName(), query.team())) return false;
        if (!contains(warp.getCountryCode(), query.geo()) && !contains(warp.getAddress(), query.geo())) return false;
        return query.label().isBlank() || warp.getLabels().stream().anyMatch(label -> contains(label, query.label()));
    }

    private static boolean contains(String text, String value) {
        return value.isBlank() || text != null && normalize(text).contains(value);
    }

    private void add(Field field, Warp warp, String text, String language) {
        if (text == null) return;
        for (String word : new HashSet<>(Arrays.asList(normalize(text).split("[^\\p{L}\\p{N}]+")))) {
            if (!word.isEmpty()) indexes.get(field).computeIfAbsent(word, ignored -> new ArrayList<>())
                    .add(new Hit(warp, language));
        }
    }

    private static int matchQuality(String term, String word) {
        if (word.equals(term)) return 30;
        if (word.startsWith(term)) return 15;
        if (term.length() <= 48 && word.length() <= 48 && term.length() >= 4
                && Math.abs(term.length() - word.length()) <= (term.length() >= 8 ? 2 : 1)
                && editDistance(term, word) <= (term.length() >= 8 ? 2 : 1)) return 1;
        return 0;
    }

    private static int editDistance(String a, String b) {
        int[] previous = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) previous[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int[] current = new int[b.length() + 1];
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            }
            previous = current;
        }
        return previous[b.length()];
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).trim();
    }

    private record Query(List<String> terms, String label, String group, String geo, String world,
                         String team, String language, boolean highlight, GeoFilter geoFilter) { }

    private static Query parse(String input) {
        List<String> terms = new ArrayList<>();
        String label = "", group = "", geo = "", world = "", team = "", language = "";
        boolean highlight = false;
        GeoFilter geoFilter = GeoFilter.ANY;
        for (String part : splitQuery(input.length() > 256 ? input.substring(0, 256) : input)) {
            int colon = part.indexOf(':');
            String key = colon < 0 ? "" : part.substring(0, colon).toLowerCase(Locale.ROOT);
            String value = colon < 0 ? "" : normalize(part.substring(colon + 1));
            if (value.isBlank()) {
                terms.addAll(words(part));
                continue;
            }
            switch (key) {
                case "label" -> label = value;
                case "group" -> group = value;
                case "geo" -> geo = value;
                case "world" -> world = value;
                case "team" -> team = value;
                case "lang" -> language = value;
                case "highlight" -> highlight = value.equals("true") || value.equals("yes");
                case "type" -> {
                    if (value.equals("geocoded")) geoFilter = GeoFilter.GEOCODED;
                    else if (value.equals("minecraft")) geoFilter = GeoFilter.MINECRAFT;
                    else terms.addAll(words(part));
                }
                default -> terms.addAll(words(part));
            }
        }
        return new Query(terms.size() > 12 ? terms.subList(0, 12) : terms,
                label, group, geo, world, team, language, highlight, geoFilter);
    }

    private static List<String> words(String text) {
        return Arrays.stream(normalize(text).split("[^\\p{L}\\p{N}]+"))
                .filter(word -> !word.isEmpty()).toList();
    }

    private static List<String> splitQuery(String input) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (char c : input.toCharArray()) {
            if (c == '"') quoted = !quoted;
            else if (Character.isWhitespace(c) && !quoted) {
                if (!current.isEmpty()) {
                    parts.add(current.toString());
                    current.setLength(0);
                }
            } else current.append(c);
        }
        if (!current.isEmpty()) parts.add(current.toString());
        return parts;
    }
}
