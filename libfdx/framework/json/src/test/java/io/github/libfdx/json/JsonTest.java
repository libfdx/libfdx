package io.github.libfdx.json;

import io.github.libfdx.collections.array.Array;
import io.github.libfdx.collections.array.ArrayView;
import io.github.libfdx.collections.iteration.ObjectIterator;
import io.github.libfdx.collections.map.ObjectMapEntry;
import io.github.libfdx.collections.map.ObjectMapView;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the json test scenario.
 *
 * @author xpenatan
 */
final class JsonTest {
    @Test
    void incrementalReaderYieldsInsideStringsAndNestedContainers() {
        String text = "{\"long\":\"" + "x".repeat(20000) + "\\uD83D\\uDE00\",\"nested\":[true,null,{\"n\":-1.25e2}]}";
        JsonReader reader = new JsonReader().begin(text);
        int steps = 0;
        while (!reader.step(31)) {
            steps++;
            assertThrows(io.github.libfdx.core.FdxException.class, reader::result);
        }
        assertTrue(steps > 600);
        assertEquals("x".repeat(20000) + "\uD83D\uDE00", reader.result().require("long").stringValue());
        assertEquals(-125f, reader.result().require("nested").require(2).require("n").floatValue());
        for (String invalid : new String[] {"[1,]", "{\"a\":1,}", "{\"a\" 1}", "true false", "\"\\uD800\""}) {
            JsonReader bad = new JsonReader().begin(invalid);
            assertThrows(io.github.libfdx.core.FdxException.class, () -> { while (!bad.step(1)) { } });
        }
    }
    @Test
    void parsesTypedTree() {
        JsonValue root = new JsonReader().parse("{\"name\":\"Ada\",\"level\":3,\"active\":true,"
                + "\"items\":[\"one\",2,null],\"escaped\":\"line\\ntext\",\"unicode\":\"\\u0041\"}");

        assertTrue(root.isObject());
        assertEquals("Ada", root.requireString("name"));
        assertEquals(3, root.intValue("level", 0));
        assertTrue(root.booleanValue("active", false));
        assertEquals("one", root.require("items").require(0).stringValue());
        assertEquals(2, root.require("items").require(1).intValue());
        assertTrue(root.require("items").require(2).isNull());
        assertEquals("line\ntext", root.requireString("escaped"));
        assertEquals("A", root.requireString("unicode"));
    }

    @Test
    void writesCompactAndPrettyJson() {
        JsonValue root = JsonValue.object()
                .put("name", "Ada")
                .put("level", 3)
                .put("items", JsonValue.array().add("one").add(2).add(JsonValue.nullValue()));

        String compact = JsonWriter.compact(root);
        assertEquals("{\"name\":\"Ada\",\"level\":3,\"items\":[\"one\",2,null]}", compact);
        assertTrue(JsonWriter.pretty(root).indexOf('\n') >= 0);
        assertEquals(2, new JsonReader().parse(compact).require("items").require(1).intValue());
    }

    @Test
    void exposesCachedReadOnlyLiveLibfdxViewsInInsertionOrder() {
        JsonValue object = JsonValue.object().put("first", 1).put("second", 2);
        ObjectMapView<String, JsonValue> members = object.objectMembers();
        assertSame(members, object.objectMembers());
        object.put("third", 3);

        Array<String> keys = new Array<String>();
        ObjectIterator<? extends ObjectMapEntry<String, JsonValue>> iterator = members.entries().iterator();
        while (iterator.hasNext()) {
            ObjectMapEntry<String, JsonValue> entry = iterator.next();
            keys.add(entry.key());
        }
        assertArrayEquals(new String[] { "first", "second", "third" }, keys.toArray(new String[0]));

        JsonValue array = JsonValue.array().add("first");
        ArrayView<JsonValue> values = array.arrayValues();
        assertSame(values, array.arrayValues());
        array.add("second");
        assertEquals(2, values.size());
        assertEquals("second", values.get(1).stringValue());
    }

    @Test
    void rejectsInvalidJson() {
        assertThrows(RuntimeException.class, () -> new JsonReader().parse("{\"bad\":01}"));
    }

    @Test
    void mapsObjectsThroughManualCodec() {
        Json json = new Json();
        json.register(Player.class, new JsonCodec<Player>() {
            @Override
            public Player read(Json json, JsonValue value) {
                return new Player(value.requireString("name"), value.intValue("level", 1));
            }

            @Override
            public void write(Json json, JsonWriter writer, Player value) {
                writer.object()
                        .name("name").value(value.name)
                        .name("level").value(value.level)
                        .endObject();
            }
        });

        Player player = json.fromJson(Player.class, "{\"name\":\"Ada\",\"level\":4}");

        assertEquals("Ada", player.name);
        assertEquals(4, player.level);
        assertEquals("{\"name\":\"Ada\",\"level\":4}", json.toJson(Player.class, player));
    }

    /**
     * Represents a player.
     *
     * @author xpenatan
     */
    private static final class Player {
        private final String name;
        private final int level;

        Player(String name, int level) {
            this.name = name;
            this.level = level;
        }
    }
}
