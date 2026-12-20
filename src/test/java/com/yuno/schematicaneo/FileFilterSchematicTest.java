package com.yuno.schematicaneo;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class FileFilterSchematicTest {

    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void listsBothFormatsAndResolvesSameBaseName() throws IOException {
        final FileFilterSchematic files = new FileFilterSchematic(false);
        final File folder = temp.newFolder("nested.schematic");
        final File classic = new File(folder, "tower.schematic");
        final File plus = new File(folder, "tower.schemplus");
        assertTrue(plus.createNewFile());
        assertEquals(plus, FileFilterSchematic.resolve(folder, "tower"));
        assertTrue(classic.createNewFile());
        assertFalse(files.accept(folder));
        assertTrue(files.accept(classic));
        assertTrue(files.accept(plus));
        assertEquals(classic, FileFilterSchematic.resolve(folder, "tower"));
        assertEquals(plus, FileFilterSchematic.resolve(folder, plus.getName()));
        assertNull(FileFilterSchematic.resolve(folder, "../" + temp.newFile("outside.schematic").getName()));
        assertFalse(FileFilterSchematic.isSchematicName("tower.schematic.bak"));
    }

    @Test
    public void keepsExplicitSuffixAndDefaultsToSchematic() {
        assertEquals("a.schematic", FileFilterSchematic.withDefaultExtension("a"));
        assertEquals("a.SCHEMPLUS", FileFilterSchematic.withDefaultExtension("a.SCHEMPLUS"));
        assertEquals("a.schematic", FileFilterSchematic.withDefaultExtension("a.schematic"));
        assertEquals("a.test", FileFilterSchematic.stripExtension("a.test.SCHEMATIC"));
    }
}
