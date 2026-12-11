package com.frostember.game.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Disposable;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds a clean, dark-fantasy Scene2D UI Skin procedurally with zero external assets.
 */
public class UiHelper implements Disposable {
    public final Skin skin;
    public final BitmapFont fontSmall;
    public final BitmapFont fontMed;
    public final BitmapFont fontLarge;
    private final List<Texture> ownedTextures = new ArrayList<>();

    public UiHelper() {
        skin = new Skin();

        fontSmall = createCrispFont(1.35f);
        fontMed = createCrispFont(1.75f);
        fontLarge = createCrispFont(2.60f);

        skin.add("font-small", fontSmall, BitmapFont.class);
        skin.add("font-med", fontMed, BitmapFont.class);
        skin.add("font-large", fontLarge, BitmapFont.class);

        NinePatchDrawable darkPanel = makeNinePatch(0x0E1626EB, 0x334155FF, 2);
        NinePatchDrawable frostPanel = makeNinePatch(0x0F1C2EF2, 0x38BDF8FF, 2);
        NinePatchDrawable goldPanel = makeNinePatch(0x1C1917F2, 0xF59E0BFF, 2);

        NinePatchDrawable btnUp = makeNinePatch(0x1E293BFF, 0x475569FF, 2);
        NinePatchDrawable btnDown = makeNinePatch(0x334155FF, 0x38BDF8FF, 2);
        NinePatchDrawable btnChecked = makeNinePatch(0x0C4A6EFF, 0x38BDF8FF, 2);

        TextureRegionDrawable scrollBg = makeSolidDrawable(0x0B1120DD);
        TextureRegionDrawable scrollKnob = makeSolidDrawable(0x38BDF8CC);
        TextureRegionDrawable sliderBg = makeSolidDrawable(0x1E293BFF);
        TextureRegionDrawable sliderKnob = makeSolidDrawable(0x38BDF8FF);
        TextureRegionDrawable cursor = makeSolidDrawable(0xFACC15FF);

        skin.add("panel-dark", darkPanel, Drawable.class);
        skin.add("panel-frost", frostPanel, Drawable.class);
        skin.add("panel-gold", goldPanel, Drawable.class);
        skin.add("btn-up", btnUp, Drawable.class);
        skin.add("btn-down", btnDown, Drawable.class);
        skin.add("btn-checked", btnChecked, Drawable.class);

        Label.LabelStyle lblSmall = new Label.LabelStyle(fontSmall, Color.WHITE);
        Label.LabelStyle lblMed = new Label.LabelStyle(fontMed, Color.WHITE);
        Label.LabelStyle lblLarge = new Label.LabelStyle(fontLarge, Color.WHITE);
        skin.add("default", lblMed);
        skin.add("small", lblSmall);
        skin.add("large", lblLarge);

        TextButton.TextButtonStyle tb = new TextButton.TextButtonStyle();
        tb.up = btnUp;
        tb.down = btnDown;
        tb.over = btnDown;
        tb.font = fontMed;
        tb.fontColor = Color.WHITE;
        tb.downFontColor = new Color(0x38BDF8FF);
        skin.add("default", tb);

        TextButton.TextButtonStyle tbToggle = new TextButton.TextButtonStyle(tb);
        tbToggle.checked = btnChecked;
        skin.add("toggle", tbToggle);

        TextButton.TextButtonStyle tbSmall = new TextButton.TextButtonStyle(tb);
        tbSmall.font = fontSmall;
        skin.add("small", tbSmall);

        Window.WindowStyle ws = new Window.WindowStyle();
        ws.titleFont = fontMed;
        ws.titleFontColor = new Color(0x38BDF8FF);
        ws.background = frostPanel;
        ws.stageBackground = makeSolidDrawable(0x020617AA);
        skin.add("default", ws);

        ScrollPane.ScrollPaneStyle sp = new ScrollPane.ScrollPaneStyle();
        sp.background = scrollBg;
        sp.vScroll = sliderBg;
        sp.vScrollKnob = scrollKnob;
        skin.add("default", sp);

        Slider.SliderStyle sl = new Slider.SliderStyle();
        sl.background = sliderBg;
        sl.background.setMinHeight(12f);
        sl.knob = sliderKnob;
        sl.knob.setMinWidth(26f);
        sl.knob.setMinHeight(26f);
        skin.add("default-horizontal", sl);

        CheckBox.CheckBoxStyle cb = new CheckBox.CheckBoxStyle();
        cb.checkboxOff = makeSolidSized(26, 26, 0x1E293BFF, 0x64748BFF);
        cb.checkboxOn = makeSolidSized(26, 26, 0x0284C7FF, 0xE0F2FEFF);
        cb.font = fontMed;
        cb.fontColor = Color.WHITE;
        skin.add("default", cb);

        TextField.TextFieldStyle tf = new TextField.TextFieldStyle();
        tf.font = fontMed;
        tf.fontColor = Color.WHITE;
        tf.background = btnUp;
        tf.focusedBackground = btnDown;
        tf.cursor = cursor;
        tf.selection = scrollKnob;
        skin.add("default", tf);
    }

    private BitmapFont createCrispFont(float scale) {
        FileHandle fnt = Gdx.files.internal("fonts/lsans-15.fnt");
        FileHandle png = Gdx.files.internal("fonts/lsans-15.png");
        BitmapFont f = (fnt.exists() && png.exists())
            ? new BitmapFont(fnt, png, false)
            : new BitmapFont();
        f.getRegion().getTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        f.getData().setScale(scale);
        return f;
    }

    private NinePatchDrawable makeNinePatch(int fillRgba, int borderRgba, int borderPx) {
        int s = 18;
        Pixmap pm = new Pixmap(s, s, Pixmap.Format.RGBA8888);
        pm.setColor(borderRgba);
        pm.fill();
        pm.setColor(fillRgba);
        pm.fillRectangle(borderPx, borderPx, s - borderPx * 2, s - borderPx * 2);
        // Subtle inner top bevel highlight
        pm.setColor(1f, 1f, 1f, 0.08f);
        pm.fillRectangle(borderPx, borderPx, s - borderPx * 2, 2);

        Texture tex = new Texture(pm);
        pm.dispose();
        ownedTextures.add(tex);
        NinePatch np = new NinePatch(new TextureRegion(tex), 5, 5, 5, 5);
        return new NinePatchDrawable(np);
    }

    private TextureRegionDrawable makeSolidDrawable(int rgba) {
        Pixmap pm = new Pixmap(4, 4, Pixmap.Format.RGBA8888);
        pm.setColor(rgba);
        pm.fill();
        Texture tex = new Texture(pm);
        pm.dispose();
        ownedTextures.add(tex);
        return new TextureRegionDrawable(new TextureRegion(tex));
    }

    private TextureRegionDrawable makeSolidSized(int w, int h, int fillRgba, int borderRgba) {
        Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        pm.setColor(borderRgba);
        pm.fill();
        pm.setColor(fillRgba);
        pm.fillRectangle(3, 3, w - 6, h - 6);
        Texture tex = new Texture(pm);
        pm.dispose();
        ownedTextures.add(tex);
        return new TextureRegionDrawable(new TextureRegion(tex));
    }

    public static TextButton coloredBtn(Skin skin, String text, int tintRgba) {
        TextButton b = new TextButton(text, skin);
        b.setColor(new Color(tintRgba));
        return b;
    }

    public static TextButton smallBtn(Skin skin, String text, int tintRgba) {
        TextButton b = new TextButton(text, skin, "small");
        b.setColor(new Color(tintRgba));
        return b;
    }

    public static Label label(Skin skin, String text, String style, int rgba) {
        Label l = new Label(text, skin, style);
        l.setColor(new Color(rgba));
        return l;
    }

    @Override
    public void dispose() {
        skin.dispose();
        for (Texture t : ownedTextures) t.dispose();
        ownedTextures.clear();
    }
}
