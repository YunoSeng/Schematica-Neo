package com.yuno.schematicaneo.world.schematic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntitySkull;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.yuno.schematicaneo.SchematicaNeo;
import com.yuno.schematicaneo.api.ISchematic;
import com.yuno.schematicaneo.client.util.BlockList;
import com.yuno.schematicaneo.client.util.BlockList.WrappedItemStack;
import com.yuno.schematicaneo.client.util.BlockToItemStack;
import com.yuno.schematicaneo.client.world.SchematicWorld;
import com.yuno.schematicaneo.handler.DownloadHandler;
import com.yuno.schematicaneo.nbt.NBTHelper;
import com.yuno.schematicaneo.network.message.MessageCapabilities;
import com.yuno.schematicaneo.network.message.MessageDownloadBegin;
import com.yuno.schematicaneo.network.message.MessageDownloadChunk;
import com.yuno.schematicaneo.proxy.ServerProxy;
import com.yuno.schematicaneo.reference.Constants;
import com.yuno.schematicaneo.reference.Names;
import com.yuno.schematicaneo.world.storage.Schematic;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.registry.FMLControlledNamespacedRegistry;
import cpw.mods.fml.common.registry.GameData;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class SchematicAlphaTest {

    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void legacyFilesAndCurrentDownloadsPreserveWideBlockData() throws Exception {
        runFixture("wideBlockData");
    }

    @Test
    public void savedSkullOwnerMattersEvenWhenBlockMetadataMatches() throws Exception {
        runFixture("skullOwners");
    }

    @Test
    public void reservesExactPlayerHeadStockBeforeSubstitutes() throws Exception {
        runFixture("playerHeadStock");
    }

    @Test
    public void discardsLegacyChunkSentAfterBeginTimeout() throws Exception {
        runFixture("legacyChunkAfterBeginTimeout");
    }

    @Test
    public void keepsHiddenBlocksAndExtendedMetadataWhenTransforming() throws Exception {
        runFixture("hiddenBlocks");
    }

    @Test
    public void loadsPrinterWithoutOptionalMods() throws Exception {
        runFixture("printer");
    }

    @Test
    public void clipboardCopiesTileDataWithoutOverwritingOccupiedCells() throws Exception {
        runFixture("clipboard");
    }

    private void runFixture(String name) throws Exception {
        // Forge's registry expects to be loaded by LaunchWrapper, including when no game is running.
        final String[] entries = System.getProperty("schematic.test.classpath", System.getProperty("java.class.path"))
            .split(File.pathSeparator);
        final URL[] classpath = new URL[entries.length];
        for (int i = 0; i < entries.length; i++) {
            classpath[i] = new File(entries[i]).toURI()
                .toURL();
        }
        final LaunchClassLoader previous = Launch.classLoader;
        try (LaunchClassLoader loader = new LaunchClassLoader(classpath)) {
            Launch.classLoader = loader;
            loader.loadClass(Fixture.class.getName())
                .getMethod(name, File.class)
                .invoke(null, this.temp.getRoot());
        } finally {
            Launch.classLoader = previous;
        }
    }

    public static class Fixture {

        private static void bootstrap(File gameDir) throws ReflectiveOperationException {
            Loader.injectData("7", "10", "99", "99", "1.7.10", "9.05", gameDir, Collections.emptyList());
            // Simulate a discovered mod list for compatibility checks in the headless fixture.
            final Field namedMods = Loader.class.getDeclaredField("namedMods");
            namedMods.setAccessible(true);
            namedMods.set(Loader.instance(), Collections.emptyMap());
            Bootstrap.func_151354_b();
            SchematicaNeo.proxy = new ServerProxy() {

                @Override
                public File getDataDirectory() {
                    return gameDir;
                }
            };
        }

        public static void printer(File gameDir) throws ReflectiveOperationException {
            bootstrap(gameDir);
            final com.yuno.schematicaneo.client.printer.SchematicPrinter printer =
                com.yuno.schematicaneo.client.printer.SchematicPrinter.INSTANCE;
            assertNotNull(printer);
            assertFalse(printer.isSortByDistance());
            printer.toggleSortByDistance();
            assertTrue(printer.isSortByDistance());
            printer.setSchematic(null);
            Class.forName("com.yuno.schematicaneo.client.printer.PrinterInteraction");
        }

        public static void clipboard(File gameDir) throws ReflectiveOperationException {
            bootstrap(gameDir);
            final Schematic source = new Schematic(null, 2, 1, 1);
            source.setBlock(0, 0, 0, Blocks.skull, 1);
            final TileEntitySkull original = new TileEntitySkull();
            original.func_145903_a(7);
            source.setTileEntity(0, 0, 0, original);
            source.setBlock(1, 0, 0, Blocks.dirt, 65535);
            final Schematic target = new Schematic(null, 5, 1, 1);
            target.setBlock(3, 0, 0, Blocks.stone, 300);
            final Method merge = com.yuno.schematicaneo.client.handler.SchematicEditorHandler.class
                .getDeclaredMethod("mergeInto", Schematic.class, ISchematic.class, int.class, int.class, int.class);
            merge.setAccessible(true);
            merge.invoke(null, target, source, 1, 0, 0);
            merge.invoke(null, target, source, 3, 0, 0);
            assertEquals(1, target.getTileEntities().size());
            TileEntitySkull copy = (TileEntitySkull) target.getTileEntity(1, 0, 0);
            assertNotNull(copy);
            assertEquals(7, copy.func_145906_b());
            assertEquals(0, original.xCoord);
            assertEquals(65535, target.getBlockMetadata(2, 0, 0));
            assertEquals(300, target.getBlockMetadata(3, 0, 0));
            assertSame(Blocks.stone, target.getBlock(3, 0, 0));
            assertNull(target.getTileEntity(3, 0, 0));
        }

        public static void hiddenBlocks(File gameDir) throws ReflectiveOperationException {
            bootstrap(gameDir);
            for (int mode : new int[] { SchematicWorld.VISIBILITY_LAYER, SchematicWorld.VISIBILITY_BLOCK,
                SchematicWorld.VISIBILITY_SELECTION }) {
                final Schematic source = new Schematic(new ItemStack(Blocks.stone), 2, 2, 1);
                source.setBlock(0, 0, 0, Blocks.stone, 0);
                source.setBlock(1, 1, 0, Blocks.dirt, 300);
                final SchematicWorld world = new SchematicWorld(source, "test.SCHEMPLUS");
                world.isRenderingLayer = mode == SchematicWorld.VISIBILITY_LAYER;
                world.visibilityMode = mode;
                world.visibilityBlock = Blocks.stone;
                world.flip(ForgeDirection.EAST);
                assertSame(Blocks.dirt, world.getBlockIncludingHiddenLayers(0, 1, 0));
                world.rotate(ForgeDirection.UP);
                assertEquals(mode, world.visibilityMode);
                assertEquals(mode == SchematicWorld.VISIBILITY_LAYER, world.isRenderingLayer);
                assertSame(Blocks.dirt, world.getBlockIncludingHiddenLayers(0, 1, 0));
                assertEquals(300, world.getBlockMetadata(0, 1, 0));
                assertEquals("test", world.name);
            }
        }

        public static void skullOwners(File gameDir) throws ReflectiveOperationException {
            bootstrap(gameDir);
            final SchematicWorld expected = skullWorld("Builder", null);
            final SchematicWorld different = skullWorld("Other", new UUID(0, 1));
            final SchematicWorld same = skullWorld("builder", null);
            final SchematicWorld resolved = skullWorld("builder", new UUID(0, 2));
            final SchematicWorld differentId = skullWorld("builder", new UUID(0, 1));
            assertFalse(BlockToItemStack.matchesSavedState(Blocks.skull, null, different, 0, 0, 0, expected, 0, 0, 0));
            assertTrue(BlockToItemStack.matchesSavedState(Blocks.skull, null, same, 0, 0, 0, expected, 0, 0, 0));
            assertTrue(BlockToItemStack.matchesSavedState(Blocks.skull, null, resolved, 0, 0, 0, expected, 0, 0, 0));
            assertFalse(BlockToItemStack.matchesSavedState(Blocks.skull, null, same, 0, 0, 0, resolved, 0, 0, 0));
            assertFalse(
                BlockToItemStack.matchesSavedState(Blocks.skull, null, differentId, 0, 0, 0, resolved, 0, 0, 0));
        }

        public static void playerHeadStock(File gameDir) throws ReflectiveOperationException {
            bootstrap(gameDir);
            final ItemStack stock = new ItemStack(Items.skull, 1, 3);
            final NBTTagCompound tag = new NBTTagCompound();
            tag.setString("SkullOwner", "builder");
            stock.setTagCompound(tag);
            final ItemStack exact = BlockToItemStack
                .getItemStack(null, Blocks.skull, skullWorld("Builder", null), 0, 0, 0);
            final ItemStack resolved = BlockToItemStack
                .getItemStack(null, Blocks.skull, skullWorld("Builder", new UUID(0, 1)), 0, 0, 0);
            assertTrue(BlockToItemStack.matchesBlockStock(stock, exact));
            assertFalse(BlockToItemStack.matchesBlockStock(stock, resolved));
            assertTrue(BlockToItemStack.matchesBlockStock(resolved.copy(), resolved));
            assertTrue(BlockToItemStack.matchesPlaced(resolved, exact));

            final WrappedItemStack legacyRow = new WrappedItemStack(exact, 0, 1);
            final WrappedItemStack resolvedRow = new WrappedItemStack(resolved, 0, 1);
            final List<WrappedItemStack> rows = Arrays.asList(resolvedRow, legacyRow);
            final Method count = BlockList.class
                .getDeclaredMethod("countPlayerHeadStock", List.class, ItemStack[].class, BiPredicate.class);
            count.setAccessible(true);
            final BiPredicate<ItemStack, ItemStack> verified = (candidate, target) -> candidate == stock
                && target == resolved;
            final ItemStack[] inventory = { stock };
            count.invoke(null, rows, inventory, verified);
            assertEquals(1, legacyRow.inventory);
            assertEquals(0, resolvedRow.inventory);
            assertEquals(0, resolvedRow.getManualSubstitutes());

            stock.stackSize = 2;
            count.invoke(null, rows, inventory, verified);
            assertEquals(1, legacyRow.inventory);
            final String status = resolvedRow.getFormattedAmountRequired("Required", "Available");
            assertTrue(status, "\u00a7cRequired:1".equals(status));
            assertEquals(0, resolvedRow.inventory);
            assertEquals(1, resolvedRow.getManualSubstitutes());
            assertEquals(2, stock.stackSize);

            legacyRow.placed = 1;
            stock.stackSize = 1;
            count.invoke(null, rows, inventory, verified);
            assertEquals(0, legacyRow.inventory);
            assertEquals(0, resolvedRow.inventory);
            assertEquals(1, resolvedRow.getManualSubstitutes());

            count.invoke(null, rows, new ItemStack[] { stock, resolved.copy() }, verified);
            assertEquals(1, resolvedRow.inventory);
            assertEquals(0, resolvedRow.getManualSubstitutes());
            final String exactStatus = resolvedRow.getFormattedAmountRequired("Required", "Available");
            assertTrue(exactStatus, "\u00a7aAvailable".equals(exactStatus));
        }

        private static SchematicWorld skullWorld(String owner, UUID id) {
            final Schematic schematic = new Schematic(new ItemStack(Blocks.stone), 1, 1, 1);
            assertTrue(schematic.setBlock(0, 0, 0, Blocks.skull, 1));
            final TileEntitySkull skull = new TileEntitySkull();
            final NBTTagCompound data = new NBTTagCompound();
            data.setByte("SkullType", (byte) 3);
            final NBTTagCompound profile = new NBTTagCompound();
            profile.setString("Name", owner);
            if (id != null) {
                profile.setString("Id", id.toString());
            }
            data.setTag("Owner", profile);
            skull.readFromNBT(data);
            schematic.setTileEntity(0, 0, 0, skull);
            return new SchematicWorld(schematic);
        }

        public static void wideBlockData(File gameDir) throws Exception {
            bootstrap(gameDir);
            final Method register = FMLControlledNamespacedRegistry.class
                .getDeclaredMethod("addObjectRaw", int.class, String.class, Object.class);
            register.setAccessible(true);
            final int[] ids = { 0x10C, 0xFEBA, 0x20D, 0x1000, 0xFFFF, 0x10006 };
            final int[] metadata = { 3, 0xFF, 0x100, 0xABCD, 0xFFFF, 0xFE01 };
            final Block[] blocks = new Block[ids.length];
            final Schematic source = new Schematic(new ItemStack(Blocks.stone), ids.length, 1, 1);
            for (int x = 0; x < ids.length; x++) {
                blocks[x] = new Block(Material.rock) {};
                register.invoke(GameData.getBlockRegistry(), ids[x], "fixture:block" + x, blocks[x]);
                assertTrue(source.setBlock(x, 0, 0, blocks[x], metadata[x]));
            }
            final SchematicAlpha format = new SchematicAlpha();
            final NBTTagCompound tags = new NBTTagCompound();

            assertTrue(format.writeToNBT(tags, source, null));
            assertEquals(3, tags.getByte(Names.NBT.BLOCK_ID_BYTES));
            assertCells(format.readFromNBT(tags), blocks, metadata);

            for (String extension : new String[] { ".schematic", ".schemplus", ".SCHEMPLUS" }) {
                File file = new File(gameDir, "wide" + extension);
                assertTrue(SchematicFormat.writeToFile(file, source, null));
                assertCells(SchematicFormat.readFromFile(file), blocks, metadata);
            }

            // Older compatibility builds wrote Add with one high byte per cell and a packed preview.
            final NBTTagCompound branchTags = new NBTTagCompound();
            branchTags.setShort(Names.NBT.WIDTH, (short) 2);
            branchTags.setShort(Names.NBT.HEIGHT, (short) 1);
            branchTags.setShort(Names.NBT.LENGTH, (short) 1);
            branchTags.setByteArray(Names.NBT.BLOCKS, new byte[] { 0x0C, (byte) 0xBA });
            branchTags.setByteArray(Names.NBT.ADD_BLOCKS, new byte[] { 0x1E });
            branchTags.setByteArray(Names.NBT.ADD_BLOCKS_SCHEMATICA, new byte[] { 1, (byte) 0xFE });
            branchTags.setByteArray(Names.NBT.DATA, new byte[] { 3, (byte) 0xFF });
            assertCells(format.readFromNBT(branchTags), new Block[] { blocks[0], blocks[1] }, new int[] { 3, 0xFF });

            branchTags.setByteArray(Names.NBT.BLOCKS, new byte[] { 0x0C, 0x0D });
            branchTags.setByteArray(Names.NBT.ADD_BLOCKS, new byte[] { 0x12 });
            branchTags.setByteArray(Names.NBT.ADD_BLOCKS_SCHEMATICA, new byte[] { (byte) 0xFE });
            final Block[] classicBlocks = { blocks[0], blocks[2] };
            final int[] classicMetadata = { 3, 0xFF };
            assertCells(format.readFromNBT(branchTags), classicBlocks, classicMetadata);
            branchTags.setByteArray(Names.NBT.ADD_BLOCKS_SCHEMATICA, new byte[0]);
            final ISchematic classic = format.readFromNBT(branchTags);
            assertCells(classic, classicBlocks, classicMetadata);
            assertTrue(format.writeToNBT(branchTags, classic, null));
            assertFalse(branchTags.hasKey(Names.NBT.ADD_BLOCKS_SCHEMATICA));
            assertCells(format.readFromNBT(branchTags), classicBlocks, classicMetadata);

            final File download = new File(gameDir, "download.schemplus");
            final Schematic single = new Schematic(source.getIcon(), 1, 1, 1);
            assertTrue(single.setBlock(0, 0, 0, blocks[0], 3));
            assertTrue(SchematicFormat.writeToFile(download, single, null));
            assertCells(SchematicFormat.readFromFile(download), new Block[] { blocks[0] }, new int[] { 3 });

            assertTrue(format.writeToNBT(tags, single, null));
            assertEquals(1, tags.getByte(Names.NBT.BLOCK_ID_BYTES));
            assertFalse(tags.hasKey(Names.NBT.DATA_HIGH));
            assertFalse(tags.hasKey(Names.NBT.ADD_BLOCKS_HIGH));
            assertCells(format.readFromNBT(tags, true), new Block[] { blocks[0] }, new int[] { 3 });

            assertDownloadRoundTrip(source, blocks, metadata);
            // Old single-block schemplus files used one unpacked high byte with no width tag.
            tags.removeTag(Names.NBT.BLOCK_ID_BYTES);
            tags.setByteArray(Names.NBT.ADD_BLOCKS, new byte[] { 1 });
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(download)) {
                net.minecraft.nbt.CompressedStreamTools.writeCompressed(tags, out);
            }
            assertCells(SchematicFormat.readFromFile(download), new Block[] { blocks[0] }, new int[] { 3 });
        }

        public static void legacyChunkAfterBeginTimeout(File gameDir) throws ReflectiveOperationException {
            bootstrap(gameDir);
            final ByteBuf packet = Unpooled.buffer();
            try {
                // Old servers send this layout after the client refuses to acknowledge their begin packet.
                packet.writeShort(0);
                packet.writeShort(0);
                packet.writeShort(0);
                final int cells = Constants.SchematicChunk.WIDTH * Constants.SchematicChunk.HEIGHT
                    * Constants.SchematicChunk.LENGTH;
                for (int index = 0; index < cells; index++) {
                    packet.writeInt(0);
                    packet.writeByte(0);
                }
                ByteBufUtils.writeTag(packet, NBTHelper.writeTileEntitiesToCompound(Collections.emptyList()));
                ByteBufUtils.writeTag(packet, NBTHelper.writeEntitiesToCompound(Collections.emptyList()));

                final MessageDownloadChunk chunk = new MessageDownloadChunk();
                chunk.fromBytes(packet);
                assertFalse(packet.isReadable());
                assertNull(chunk.onMessage(chunk, null));
                assertNull(DownloadHandler.INSTANCE.schematic);
            } finally {
                packet.release();
            }
        }

        private static void assertDownloadRoundTrip(Schematic source, Block[] blocks, int[] metadata) {
            final ByteBuf packet = Unpooled.buffer();
            try {
                new MessageCapabilities(true, true, true).toBytes(packet);
                packet.skipBytes(3);
                assertEquals(DownloadHandler.PROTOCOL_VERSION, packet.readUnsignedByte());
                packet.clear();
                new MessageDownloadBegin(source).toBytes(packet);
                final ByteBuf legacyReader = packet.duplicate();
                ByteBufUtils.readItemStack(legacyReader);
                assertEquals(0, legacyReader.readShort());
                assertEquals(0, legacyReader.readShort());
                assertEquals(0, legacyReader.readShort());
                final MessageDownloadBegin begin = new MessageDownloadBegin();
                begin.fromBytes(packet);
                assertEquals(source.getWidth(), begin.width);
                assertFalse(packet.isReadable());
                DownloadHandler.INSTANCE.serverProtocolVersion = DownloadHandler.PROTOCOL_VERSION;
                assertNotNull(begin.onMessage(begin, null));

                packet.clear();
                new MessageDownloadChunk(source, 0, 0, 0).toBytes(packet);
                final MessageDownloadChunk chunk = new MessageDownloadChunk();
                chunk.fromBytes(packet);
                assertFalse(packet.isReadable());
                assertNotNull(chunk.onMessage(chunk, null));
                assertCells(DownloadHandler.INSTANCE.schematic, blocks, metadata);
            } finally {
                DownloadHandler.INSTANCE.schematic = null;
                DownloadHandler.INSTANCE.serverProtocolVersion = 0;
                packet.release();
            }
        }

        private static void assertCells(ISchematic schematic, Block[] blocks, int[] metadata) {
            for (int x = 0; x < blocks.length; x++) {
                assertSame(blocks[x], schematic.getBlock(x, 0, 0));
                assertEquals(metadata[x], schematic.getBlockMetadata(x, 0, 0));
            }
        }
    }
}
