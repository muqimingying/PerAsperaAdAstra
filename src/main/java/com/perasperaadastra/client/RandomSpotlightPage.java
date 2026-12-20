package com.perasperaadastra.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import vazkii.patchouli.api.IVariable;
import vazkii.patchouli.client.book.BookContentsBuilder;
import vazkii.patchouli.client.book.BookEntry;
import vazkii.patchouli.client.book.gui.GuiBookEntry;
import vazkii.patchouli.client.book.page.abstr.PageWithText;

import java.util.Random;

/**
 * 自定义 Patchouli 页面：和自带的 spotlight（聚光灯）页面长得一样，
 * 区别是 item 给出一组物品时，每秒从这组物品里随机挑一个展示（自带页面是按顺序轮播）。
 * <p>
 * 在指南书的 entries/*.json 里写成 "type": "perasperaadastra:random_spotlight"，
 * "item" 写成物品 ID 的数组即可。注册在 {@link PerAsperaAdAstraModClient#onClientSetup}。
 */
public class RandomSpotlightPage extends PageWithText {

    /** 与 JSON 字段同名，由 Patchouli 的 Gson 反序列化填入。 */
    public IVariable item;
    public String title;
    public boolean linkRecipe;

    private transient ItemStack[] stacks;
    private transient int current = -1;
    private transient int lastStep = -1;
    private transient final Random random = new Random();

    @Override
    public void build(Level level, BookEntry entry, BookContentsBuilder builder, int pageNum) {
        super.build(level, entry, builder, pageNum);
        this.stacks = item != null ? item.as(ItemStack[].class) : new ItemStack[0];
        if (this.stacks == null) {
            this.stacks = new ItemStack[0];
        }
        if (linkRecipe) {
            for (ItemStack stack : stacks) {
                entry.addRelevantStack(builder, stack, pageNum);
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int itemWidth = 66;
        int itemHeight = 26;
        RenderSystem.enableBlend();
        graphics.blit(book.craftingTexture, 58 - itemWidth / 2, 10, 0.0F, (float) (128 - itemHeight), itemWidth, itemHeight, 128, 256);

        Component titleComponent;
        if (title != null && !title.isEmpty()) {
            titleComponent = i18nText(title);
        } else if (stacks.length > 0) {
            titleComponent = stacks[0].getHoverName();
        } else {
            titleComponent = Component.empty();
        }
        parent.drawCenteredStringNoShadow(graphics, titleComponent.getVisualOrderText(), 58, 0, book.headerColor);

        if (stacks.length > 0) {
            int step = parent.getTicksInBook() / 20;
            if (step != lastStep) {
                lastStep = step;
                if (stacks.length == 1) {
                    current = 0;
                } else {
                    int next = random.nextInt(stacks.length);
                    if (next == current) {
                        next = (next + 1 + random.nextInt(stacks.length - 1)) % stacks.length;
                    }
                    current = next;
                }
            }
            parent.renderItemStack(graphics, 50, 15, mouseX, mouseY, stacks[current]);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public int getTextHeight() {
        return 40;
    }
}