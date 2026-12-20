package com.yuno.schematicaneo.network.message;

import com.yuno.schematicaneo.SchematicaNeo;
import com.yuno.schematicaneo.client.printer.SchematicPrinter;
import com.yuno.schematicaneo.handler.DownloadHandler;
import com.yuno.schematicaneo.proxy.ClientProxy;
import com.yuno.schematicaneo.reference.Reference;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class MessageCapabilities implements IMessage, IMessageHandler<MessageCapabilities, IMessage> {

    public boolean isPrinterEnabled;
    public boolean isSaveEnabled;
    public boolean isLoadEnabled;
    private int downloadProtocolVersion;

    public MessageCapabilities() {
        this(false, false, false);
    }

    public MessageCapabilities(boolean isPrinterEnabled, boolean isSaveEnabled, boolean isLoadEnabled) {
        this.isPrinterEnabled = isPrinterEnabled;
        this.isSaveEnabled = isSaveEnabled;
        this.isLoadEnabled = isLoadEnabled;
        this.downloadProtocolVersion = DownloadHandler.PROTOCOL_VERSION;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.isPrinterEnabled = buf.readBoolean();
        this.isSaveEnabled = buf.readBoolean();
        this.isLoadEnabled = buf.readBoolean();
        this.downloadProtocolVersion = buf.isReadable() ? buf.readUnsignedByte() : 0;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(this.isPrinterEnabled);
        buf.writeBoolean(this.isSaveEnabled);
        buf.writeBoolean(this.isLoadEnabled);
        buf.writeByte(this.downloadProtocolVersion);
    }

    @Override
    public IMessage onMessage(MessageCapabilities message, MessageContext ctx) {
        if (ClientProxy.isPendingReset) {
            SchematicaNeo.proxy.resetSettings();
            ClientProxy.isPendingReset = false;
        }

        DownloadHandler.INSTANCE.serverProtocolVersion = message.downloadProtocolVersion;
        SchematicPrinter.INSTANCE.setEnabled(message.isPrinterEnabled);
        SchematicaNeo.proxy.isSaveEnabled = message.isSaveEnabled;
        SchematicaNeo.proxy.isLoadEnabled = message.isLoadEnabled;

        Reference.logger.info(
            "Server capabilities{printer={}, save={}, load={}}",
            message.isPrinterEnabled,
            message.isSaveEnabled,
            message.isLoadEnabled);

        return null;
    }
}
