package be.mobmorph.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import be.mobmorph.MobMorph;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;

/** Het menu met alle mobs. */
public class MorphScreen extends Screen {
	private static final Set<String> SKIP = Set.of("player", "armor_stand", "mannequin");
	private static final int BUTTON_WIDTH = 100;
	private static final int ROW = 22;

	private final List<EntityType<?>> all = new ArrayList<>();
	private final List<Button> mobButtons = new ArrayList<>();
	private String filter = "";
	private int page;
	private int pages = 1;

	public MorphScreen() {
		super(Component.translatable("mobmorph.title"));
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			if (DefaultAttributes.hasSupplier(type) && !SKIP.contains(MobMorph.name(type))) all.add(type);
		}
		all.sort(Comparator.comparing(type -> type.getDescription().getString()));
	}

	@Override
	protected void init() {
		EditBox search = new EditBox(font, width / 2 - 100, 24, 200, 18, Component.translatable("mobmorph.search"));
		search.setHint(Component.translatable("mobmorph.search"));
		search.setValue(filter);
		search.setResponder(text -> {
			filter = text;
			page = 0;
			showMobs();
		});
		addRenderableWidget(search);

		int bottom = height - 26;
		addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(-1)).bounds(width / 2 - 130, bottom, 24, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("mobmorph.normal"), b -> pick(null)).bounds(width / 2 - 100, bottom, 200, 20).build());
		addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1)).bounds(width / 2 + 106, bottom, 24, 20).build());
		mobButtons.clear();
		showMobs();
	}

	private void showMobs() {
		mobButtons.forEach(this::removeWidget);
		mobButtons.clear();

		String wanted = filter.toLowerCase(Locale.ROOT).trim();
		List<EntityType<?>> found = all.stream()
				.filter(type -> type.getDescription().getString().toLowerCase(Locale.ROOT).contains(wanted)
						|| MobMorph.name(type).replace('_', ' ').contains(wanted))
				.toList();

		int columns = Math.max(1, Math.min(5, (width - 20) / (BUTTON_WIDTH + 4)));
		int rows = Math.max(1, (height - 50 - 32) / ROW);
		int perPage = columns * rows;
		pages = Math.max(1, (found.size() + perPage - 1) / perPage);
		page = Math.min(page, pages - 1);

		int left = (width - columns * (BUTTON_WIDTH + 4) + 4) / 2;
		for (int i = page * perPage; i < Math.min(found.size(), (page + 1) * perPage); i++) {
			EntityType<?> type = found.get(i);
			int slot = i - page * perPage;
			Button button = Button.builder(type.getDescription(), b -> pick(type))
					.bounds(left + slot % columns * (BUTTON_WIDTH + 4), 50 + slot / columns * ROW, BUTTON_WIDTH, 20).build();
			mobButtons.add(addRenderableWidget(button));
		}
	}

	private void turn(int by) {
		page = Math.floorMod(page + by, pages);
		showMobs();
	}

	private void pick(EntityType<?> type) {
		MobMorphClient.choose(type);
		onClose();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		String title = getTitle().getString() + "  (" + (page + 1) + "/" + pages + ")";
		graphics.drawCenteredString(font, title, width / 2, 9, 0xFFFFFFFF);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (scrollY == 0) return false;
		turn(scrollY > 0 ? -1 : 1);
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
