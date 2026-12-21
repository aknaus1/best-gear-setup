package com.bestgearsetup.ui;

import com.bestgearsetup.SetupActions;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.function.Consumer;
import javax.swing.*;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.gameval.SpriteID.Wornicons;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.AsyncBufferedImage;
import static com.bestgearsetup.ui.PanelParts.*;
import static com.bestgearsetup.data.Slot.*;

/**
 * The worn-equipment layout from the game:
 * <pre>
 *        head
 *  cape  neck  ammo
 *  weapon body shield
 *        legs
 *  hands feet  ring
 * </pre>
 * Slots filled for defence / prayer are highlighted blue, locked slots get an orange frame and padlock
 * (red when the lock could not be applied, with the locked item shown faded), and a corner marker shows
 * whether the item is owned (green), to buy (yellow) or untradeable (orange). A tick in the top-right corner
 * marks items currently worn, so a missing piece stands out; it is read when painted and follows the worn
 * equipment live. A left click picks the slot for its what-if swaps; the slot whose swaps are open has an accent frame.
 */
class EquipmentGrid extends JPanel {
    static final int SLOT_SIZE = 44;
    private static final Color TILE = new Color(0x3E3529), TILE_EDGE = new Color(0x5A4D3B);
    /** #3D6FC4 at alpha 150. */
    private static final Color FILLED = new Color(0x963D6FC4, true),
        LOCKED = new Color(0xFF981F),
        BLOCKED = new Color(0xFF4D4D),
        OWNED = new Color(0x6BD56B),
        BUY = new Color(0xFFD24D),
        UNTRADEABLE = new Color(0xFF9F40), WORN = new Color(0x7CF07C);
    private static final Composite FADED = AlphaComposite.SrcOver.derive(.35f);
    private static final Stroke TICK = Controls.roundStroke(1.75f), SHADOW = Controls.roundStroke(3.5f),
        FRAME = new BasicStroke(2f), SHACKLE = new BasicStroke(1.5f);
    private static final String TIP_FOOTER = "<i>Click: swaps; right-click: options</i>";
    private final SetupActions plugin;
    private final SpriteCache sprites;
    private Slot open;
    private final JPanel corner = clearPanel(new GridBagLayout());

    /** The empty-slot icon of each slot, in {@link Slot} order. */
    private static final int[] PLACEHOLDERS = {Wornicons.HEAD, Wornicons.CAPE, Wornicons.NECK, Wornicons.AMMUNITION,
        Wornicons.WEAPON, Wornicons.TORSO, Wornicons.SHIELD, Wornicons.LEGS, Wornicons.HANDS, Wornicons.FEET, Wornicons.RING};

    private static final Slot[] LAYOUT = {
        null, HEAD, null, CAPE, NECK, AMMO, WEAPON, BODY, SHIELD,
        null, LEGS, null, HANDS, FEET, RING,
    };

    /**
     * @param locks  how each locked slot affected the search that found this setup
     * @param onPick told the slot the player left-clicks
     */
    EquipmentGrid(Setup result, Map<Slot, LockStatus> locks, SetupActions plugin, ItemManager itemManager,
        SpriteCache sprites, int ammoCount, Consumer<Slot> onPick){
        super(new GridLayout(5, 3, 6, 4));
        setOpaque(false);
        this.plugin = plugin;
        this.sprites = sprites;
        Outfit l = result.getLoadout();
        var filled = result.getFilledSlots();
        for(int cell = 0; cell < LAYOUT.length; cell++){
            Slot slot = LAYOUT[cell];
            if(slot == null){
                add(cell == 2 ? corner : clearPanel(null));
                continue;
            }
            Gear item = l.get(slot);
            boolean darts = slot == AMMO && item == null && l.getLoadedAmmo() != null;
            var box = new SlotBox(slot, darts ? l.getLoadedAmmo() : item, darts, filled.contains(slot),
                locks.get(slot), itemManager, ammoCount);
            box.addMouseListener(new MouseAdapter(){
                @Override public void mouseClicked(MouseEvent e){
                    if(SwingUtilities.isLeftMouseButton(e)) onPick.accept(slot);
                }
            });
            add(box);
        }
        setMaximumSize(getPreferredSize());
    }

    void setOpen(Slot slot){
        open = slot;
        repaint();
    }

    /** The comparison may arrive after the equipment is already on screen. */
    void setCorner(JComponent button){
        corner.removeAll();
        if(button != null){
            corner.add(button);
            Controls.restyle(corner);
        }
        corner.revalidate();
        corner.repaint();
    }

    /** The empty-slot icon the equipment screen shows for this slot. */
    static int placeholderSprite(Slot slot){ return PLACEHOLDERS[slot.ordinal()]; }

    private static String gp(long cost){ return Budget.format(cost) + " gp"; }

    private final class SlotBox extends JComponent {
        private final Slot slot;
        private final Gear item;
        private final boolean filled;
        private final LockStatus lock;
        private final AsyncBufferedImage icon;
        private final Color marker;
        /** False for blowpipe darts, which are loaded rather than worn. */
        private final boolean wearable;
        /** The item tooltip's lines, most important first; the location and worn status are added when it is shown. */
        private final String[] itemTip;

        SlotBox(Slot slot, Gear item, boolean darts, boolean filled, LockStatus lock, ItemManager itemManager, int ammoCount){
            this.slot = slot;
            this.item = item;
            this.filled = filled;
            this.lock = lock;
            wearable = item != null && !darts;
            setPreferredSize(new Dimension(SLOT_SIZE, SLOT_SIZE));
            hand(this);
            boolean locked = lock != null, blocked = locked && lock.isBlocking();
            // A blocked item is shown faded in its empty slot and still offers Unlock.
            Gear shown = item == null && blocked ? lock.getItem() : item;
            icon = shown == null ? null : itemManager.getImage(shown.getId());
            if(icon != null) icon.onLoaded(this::repaint);
            setComponentPopupMenu(ItemMenus.create(shown, darts ? null : slot, locked, plugin));
            if(item == null){
                itemTip = null;
                marker = null;
                String reason = blocked ? "Can't use: " + escape(lock.getProblem()) : null;
                setToolTipText(shown == null
                    ? tip(reason, escape(slot.getDisplayName() + (locked ? ": " + lockDescription() : " (empty)")), TIP_FOOTER)
                    : tip(reason, "<b>Locked to " + escape(Game.titleCase(shown.getName())) + "</b>",
                        escape(lock.getEffect()), "<i>Right-click to unlock</i>"));
                return;
            }
            boolean owned = plugin.owns(item);
            marker = owned ? OWNED : !item.isTradeable() && !plugin.shopPriced(item) ? UNTRADEABLE : BUY;
            // Reserve the second and third lines for the live location and worn state.
            itemTip = new String[]{"<b>" + escape(Game.titleCase(item.getName())) + "</b>", null, null,
                priceNote(owned, ammoCount), darts ? "Loaded in blowpipe" : null,
                filled ? "Filled for defence or prayer" : null, locked ? escape(lockDescription()) : null,
                variantOfExcluded() ? "Variant of an excluded item" : null, sameStatsVariants(), TIP_FOOTER};
            setToolTipText(tooltip(null));
        }

        private String priceNote(boolean owned, int ammoCount){
            boolean ammo = Weapons.consumedPerAttack(item), counted = ammo && ammoCount > 0;
            long held = counted && owned ? plugin.heldQuantity(item) : 0, cost = plugin.price(item);
            boolean known = ItemCosts.isKnown(cost);
            if(owned){
                long missing = ammoCount - held;
                if(counted && missing > 0)
                    return "Owned " + held + "; buy " + missing + (known ? ": " + gp(cost * missing) : "");
                return counted && held != Long.MAX_VALUE ? "Owned: " + held : "Owned";
            }
            String each = ammo ? " each" : "";
            if(plugin.shopPriced(item)){
                String currency = plugin.shopCurrency(item);
                return "Shop: " + escape(currency == null ? gp(cost) + each : currency);
            }
            if(!item.isTradeable()) return "Untradeable" + (known && cost > 0 ? "; parts " + gp(cost) : "");
            return "Buy: " + (known ? gp(cost) + each : "no current price");
        }

        private boolean worn(){ return wearable && plugin.wears(item); }

        @Override public String getToolTipText(MouseEvent event){
            if(itemTip == null) return super.getToolTipText(event);
            // Read when shown, so a deposit or a Dude, Where's My Stuff? update is reflected without a new search.
            return tooltip(plugin.itemLocations(item));
        }

        /**
         * The name, then where it is stored (kept within the limit: later places are counted when they don't fit),
         * whether it is worn, the other item lines and the footer; the tip keeps what fits.
         */
        private String tooltip(Set<String> locations){
            var lines = itemTip.clone();
            if(worn()) lines[2] = "Equipped";
            if(locations != null && !locations.isEmpty()){
                String where = "Location: " + escape(String.join(", ", locations));
                int room = TIP_WORDS - words(lines[0]);
                if(words(where) > room)
                    where = "Location: " + escape(locations.iterator().next()) + (locations.size() > 1
                        ? " +" + (locations.size() - 1) : "");
                // The only place the panel says where an item is stored: never left out, even past the limit.
                if(words(where) > room) lines[0] += "<br>" + where;
                else lines[1] = where;
            }
            return tip(lines);
        }

        /** Ornamented, kitted or recoloured copies that fight the same; owned ones first, as any can be worn instead. */
        private String sameStatsVariants(){
            var others = CosmeticVariants.others(plugin.getGameData(), item);
            if(others.isEmpty()) return "";
            Gear owned = others.stream().filter(plugin::owns).findFirst().orElse(null);
            Gear first = owned == null ? others.get(0) : owned;
            return "Same stats: " + escape(Game.titleCase(first.getName())) + (owned == null ? "" : " (owned)")
                + (others.size() == 1 ? "" : " and " + (others.size() - 1) + " more");
        }

        private boolean variantOfExcluded(){
            Game data = plugin.getGameData();
            var excluded = plugin.getExcluded();
            return data != null && !excluded.isEmpty() && !excluded.contains(item.getId())
                && data.variantFamily(item).stream().anyMatch(v -> excluded.contains(v.getId()));
        }

        private String lockDescription(){
            switch(lock.getLock().getKind()){
                case EMPTY: return "Locked empty";
                case FILL: return "Locked: filled for defence or prayer";
                default:
                    return lock.getItem() == null ? "Locked to item " + lock.getLock().getItemId()
                        : "Locked to " + Game.titleCase(lock.getItem().getName());
            }
        }

        @Override protected void paintComponent(Graphics g){
            var pen = Controls.smooth(g);
            int w = getWidth(), h = getHeight();

            var tile = sprites.get(SpriteID.Miscgraphics.EQUIPMENT_SLOT_TILE, this::repaint);
            if(tile != null){
                pen.drawImage(tile, 0, 0, w, h, null);
            } else {
                pen.setColor(TILE);
                pen.fillRoundRect(0, 0, w - 1, h - 1, 8, 8);
                pen.setColor(TILE_EDGE);
                pen.drawRoundRect(0, 0, w - 1, h - 1, 8, 8);
            }
            if(filled){
                pen.setColor(FILLED);
                pen.fillRoundRect(2, 2, w - 4, h - 4, 8, 8);
            }

            if(item != null){
                Controls.center(pen, this, icon);
            } else if(icon != null){
                Composite normal = pen.getComposite();
                pen.setComposite(FADED);
                Controls.center(pen, this, icon);
                pen.setComposite(normal);
                pen.setColor(BLOCKED);
                pen.setStroke(FRAME);
                pen.drawLine(8, h - 8, w - 8, 8);
            } else {
                Controls.center(pen, this, sprites.get(placeholderSprite(slot), this::repaint));
            }

            if(marker != null){
                pen.setColor(marker);
                pen.fillPolygon(new int[]{w - 9, w - 2, w - 2}, new int[]{h - 2, h - 2, h - 9}, 3);
            }
            if(worn()){
                // Tick in the top-right corner, outlined so it reads over the item icon.
                tick(pen, SHADOW, Color.BLACK);
                tick(pen, TICK, WORN);
            }
            if(slot == open) frame(pen, Theme.color("accent"));
            if(lock != null){
                frame(pen, lock.isBlocking() ? BLOCKED : LOCKED);
                // Padlock in the top-left corner.
                pen.setStroke(SHACKLE);
                pen.drawArc(5, 3, 6, 7, 0, 180);
                pen.fillRect(4, 7, 8, 6);
            }
            pen.dispose();
        }

        private void tick(Graphics2D g, Stroke stroke, Color color){
            int w = getWidth();
            g.setStroke(stroke);
            g.setColor(color);
            g.drawPolyline(new int[]{w - 12, w - 9, w - 4}, new int[]{7, 10, 3}, 3);
        }

        private void frame(Graphics2D g, Color color){
            g.setColor(color);
            g.setStroke(FRAME);
            g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 8, 8);
        }
    }
}
