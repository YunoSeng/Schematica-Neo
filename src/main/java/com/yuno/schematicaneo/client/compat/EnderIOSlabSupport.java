package com.yuno.schematicaneo.client.compat;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import crazypants.enderio.machine.painter.BlockPaintedSlab;
import crazypants.enderio.machine.painter.PainterUtil;
import crazypants.enderio.machine.painter.TileEntityPaintedBlock;

public final class EnderIOSlabSupport {

    private EnderIOSlabSupport() {}

    public static boolean isPaintedSlab(Block block) {
        return block instanceof BlockPaintedSlab;
    }

    public static ItemStack getItem(TileEntity tile) {
        if (tile instanceof TileEntityPaintedBlock) {
            final TileEntityPaintedBlock painted = (TileEntityPaintedBlock) tile;
            return BlockPaintedSlab
                .createItemStackForSourceBlock(painted.getSourceBlock(), painted.getSourceBlockMetadata());
        }
        return null;
    }

    public static boolean itemsMatch(ItemStack actual, ItemStack expected) {
        return PainterUtil.isMetadataEquivelent(actual, expected);
    }

    public static String getPaintName(ItemStack stack) {
        return PainterUtil.getTooltTipText(stack);
    }

    public static boolean matchesPaint(TileEntity actual, TileEntity expected) {
        return actual instanceof TileEntityPaintedBlock && expected instanceof TileEntityPaintedBlock
            && ((TileEntityPaintedBlock) actual).getSourceBlock() == ((TileEntityPaintedBlock) expected).getSourceBlock()
            && ((TileEntityPaintedBlock) actual).getSourceBlockMetadata() == ((TileEntityPaintedBlock) expected).getSourceBlockMetadata();
    }
}
