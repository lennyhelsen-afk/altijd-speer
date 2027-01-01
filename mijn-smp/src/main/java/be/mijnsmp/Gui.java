package be.mijnsmp;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Een menu in de vorm van een kist, waarin je op plaatjes klikt. */
public class Gui {
	public interface Click {
		void run(boolean shift);
	}

	private final String title;
	private final SimpleContainer icons = new SimpleContainer(54);
	private final Map<Integer, Click> clicks = new HashMap<>();

	public Gui(String title) {
		this.title = title;
	}

	public Gui put(int slot, ItemStack icon, Click click) {
		icons.setItem(slot, icon);
		if (click != null) clicks.put(slot, click);
		return this;
	}

	public void open(ServerPlayer player) {
		player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new Menu(id, inventory), Component.literal(title)));
	}

	/** Een plaatje met naam en uitleg. */
	public static ItemStack icon(ItemStack stack, String name, String... lines) {
		if (name != null) {
			stack.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.AQUA)));
		}
		List<Component> lore = Stream.of(lines)
				.map(line -> (Component) Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY))).toList();
		stack.set(DataComponents.LORE, new ItemLore(lore));
		return stack;
	}

	public static ItemStack icon(String item, String name, String... lines) {
		return icon(new ItemStack(Prices.item(item)), name, lines);
	}

	private class Menu extends ChestMenu {
		Menu(int id, Inventory inventory) {
			super(MenuType.GENERIC_9x6, id, inventory, icons, 6);
		}

		@Override
		public void clicked(int slot, int button, ClickType type, Player player) {
			// Nooit spullen verplaatsen: dit is alleen een menu.
			Click click = clicks.get(slot);
			if (click != null && (type == ClickType.PICKUP || type == ClickType.QUICK_MOVE)) click.run(type == ClickType.QUICK_MOVE);
		}

		@Override
		public ItemStack quickMoveStack(Player player, int slot) {
			return ItemStack.EMPTY;
		}
	}

	/** Het verkoopvenster: leg er spullen in en sluit het. */
	public static void openSell(ServerPlayer player) {
		SimpleContainer box = new SimpleContainer(54);
		player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new ChestMenu(MenuType.GENERIC_9x6, id, inventory, box, 6) {
			@Override
			public void removed(Player closing) {
				super.removed(closing);
				MijnSmp.sell((ServerPlayer) closing, box);
			}
		}, Component.literal("Leg hier spullen in om te verkopen")));
	}
}
