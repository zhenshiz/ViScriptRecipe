package com.viscript_recipe.gui.editor;

import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.viscript_recipe.data.RecipeRemovalRule;
import com.viscript_recipe.data.RecipeRemovalRule.Condition;
import com.viscript_recipe.data.RecipeRemovalRule.Kind;
import com.viscript_recipe.network.RecipeRemovalPreviewPackets;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;

final class RecipeRemovalRulesDialog extends Dialog {
    private final RecipeProject project;
    private final List<RecipeRemovalRule> rules = new ArrayList<>();
    private final UIElement ruleList = RecipeEditorUi.column();
    private final UIElement detail = RecipeEditorUi.column();
    private final UIElement matches = RecipeEditorUi.column();
    private final Label status = RecipeEditorUi.label(Component.empty());
    private final Button apply = new Button();
    private final RecipePreviewRequest request = new RecipePreviewRequest(this::showMatches);
    private int selected;
    private int page;
    private int[] counts = {};
    private long previewAt;

    RecipeRemovalRulesDialog(RecipeProject project) {
        this.project = project;
        var registries = Platform.getFrozenRegistry();
        for (var original : project.getRecipeFile().getRemovalRules()) {
            var copy = new RecipeRemovalRule();
            copy.deserializeNBT(registries, original.serializeNBT(registries));
            rules.add(copy);
        }
        setTitle("viscript_recipe.rules.title");
        setId("recipe_removal_rules");
        overlay.setId("rule_window");
        darkenBackground();
        setAutoClose(true);
        setClickOutsideClose(false);
        overlay.layout(l -> l.widthPercent(94).maxWidth(650).heightPercent(88).maxHeight(365));
        contentContainer.layout(l -> l.flex(1).minHeight(0).gapAll(4));
        var add = RecipeEditorUi.textButton(tr("add_rule"), Icons.ADD, event -> {
            var rule = new RecipeRemovalRule();
            rule.getConditions().add(new Condition());
            rules.add(rule);
            select(rules.size() - 1);
        });
        add.setId("rule_add");
        var sidebar = RecipeEditorUi.column().layout(l -> l.widthPercent(27).maxWidth(156).gapAll(3))
                .addChildren(add, scroll(ruleList));
        detail.layout(l -> l.flex(1).minWidth(0).gapAll(4));
        addContent(RecipeEditorUi.label(tr("order")).layout(l -> l.height(14).widthPercent(100)));
        addContent(RecipeEditorUi.row().layout(l -> l.flex(1).widthPercent(100).minHeight(0).gapAll(7))
                .addChildren(sidebar, detail));
        apply.setText(tr("apply")).setOnClick(event -> {
            project.getRecipeFile().setRemovalRules(rules);
            project.refreshRecipeProperties();
            close();
        });
        apply.setId("rule_apply");
        addButton(new Button().setText(tr("cancel")).setOnClick(event -> close()).setId("rule_cancel"));
        addButton(apply);
        select(0);
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("viscript_recipe.rules." + key, args);
    }

    private static ScrollerView scroll(UIElement content) {
        var scroller = new ScrollerView();
        scroller.layout(l -> l.flex(1).minHeight(0).minWidth(0).widthPercent(100));
        scroller.horizontalScroller.setDisplay(false);
        scroller.verticalScroller.headButton.setDisplay(false);
        scroller.verticalScroller.tailButton.setDisplay(false);
        content.layout(l -> l.widthPercent(100).gapAll(2));
        scroller.addScrollViewChild(content);
        return scroller;
    }

    private void select(int index) {
        selected = Math.clamp(index, 0, Math.max(0, rules.size() - 1));
        detail.clearAllChildren();
        if (rules.isEmpty()) {
            detail.addChild(RecipeEditorUi.label(tr("empty")));
        } else {
            var rule = rules.get(selected);
            var enabled = new Toggle().setText(tr("enabled")).setOn(rule.isEnabled(), false)
                    .setOnToggleChanged(on -> { rule.setEnabled(on); changed(); });
            enabled.layout(l -> l.width(68).flexShrink(0));
            enabled.setId("rule_enabled");
            var remove = RecipeEditorUi.iconButton(Icons.DELETE, "viscript_recipe.rules.remove_rule", event -> {
                rules.remove(selected);
                select(selected);
            });
            remove.layout(l -> l.width(16).height(16).flexShrink(0));
            remove.setId("rule_remove");
            var header = RecipeEditorUi.row().layout(l -> l.gapAll(4).height(19))
                    .addChildren(RecipeEditorUi.label(tr("all")).layout(l -> l.flex(1)), enabled, remove);
            var conditions = RecipeEditorUi.column();
            for (var condition : rule.getConditions()) conditions.addChild(conditionRow(rule, condition));
            var add = RecipeEditorUi.textButton(tr("add_condition"), Icons.ADD, event -> {
                rule.getConditions().add(new Condition());
                select(selected);
            });
            add.setId("rule_add_condition");
            conditions.addChild(add);
            status.setId("rule_preview_status");
            status.layout(l -> l.widthPercent(100).height(16));
            var preview = RecipeEditorUi.column().addClass("preview_bg").layout(l -> l.flex(1).minHeight(0).paddingAll(3).gapAll(2));
            preview.addChildren(status, scroll(matches));
            detail.addChildren(header, scroll(conditions), preview);
        }
        changed();
    }

    private UIElement conditionRow(RecipeRemovalRule rule, Condition condition) {
        int index = rule.getConditions().indexOf(condition);
        var kind = RecipeEditorUi.selector(List.of(Kind.values()), condition.getKind(), Kind::displayName, choice -> {
            if (choice != condition.getKind()) {
                condition.setKind(choice).setValue("");
                select(selected);
            }
        });
        kind.layout(l -> l.widthPercent(29).maxWidth(105));
        kind.setId("rule_kind_" + index);
        kind.setCandidateUIProvider(choice -> RecipeEditorUi.label(choice.displayName())
                .setId("rule_choice_" + index + "_" + choice.getSerializedName())
                .layout(l -> l.widthPercent(100).height(14)));
        addExternalElement(kind.dialog);
        kind.addEventListener(UIEvents.REMOVED, event -> removeExternalElement(kind.dialog));
        var field = RecipeEditorUi.textField(condition.getValue(), value -> {
            condition.setValue(value);
            changed();
        });
        field.textFieldStyle(style -> style.placeholder(tr("example." + condition.getKind().getSerializedName())));
        field.layout(l -> l.widthAuto().flex(1).minWidth(22).height(18));
        field.setId("rule_value_" + index);
        var inverse = new Toggle().setText(tr("not")).setOn(condition.isNegated(), false)
                .setOnToggleChanged(on -> { condition.setNegated(on); changed(); });
        inverse.layout(l -> l.width(44).flexShrink(0));
        inverse.setId("rule_not_" + index);
        var delete = RecipeEditorUi.iconButton(Icons.REMOVE, "viscript_recipe.rules.remove_condition", event -> {
            rule.getConditions().remove(condition);
            select(selected);
        });
        delete.layout(l -> l.width(16).height(16).flexShrink(0));
        delete.setId("rule_remove_condition_" + index);
        return RecipeEditorUi.row().layout(l -> l.widthPercent(100).height(20).gapAll(3))
                .addChildren(kind, field, inverse, delete);
    }

    private void changed() {
        request.cancel();
        page = 0;
        counts = new int[0];
        refreshList();
        matches.clearAllChildren();
        String selectedError = null;
        boolean valid = true;
        for (int i = 0; i < rules.size(); i++) {
            var rule = rules.get(i);
            try {
                rule.compile(Platform.getFrozenRegistry(), null);
            } catch (IllegalArgumentException error) {
                if (i == selected) selectedError = error.getMessage();
                if (rule.isEnabled()) valid = false;
            }
        }
        apply.setActive(valid);
        setStatus(selectedError == null ? tr("loading") : Component.literal(selectedError));
        previewAt = rules.isEmpty() ? 0 : System.currentTimeMillis() + 350;
    }

    private void refreshList() {
        ruleList.clearAllChildren();
        for (int i = 0; i < rules.size(); i++) {
            var rule = rules.get(i);
            int index = i;
            var label = Component.empty();
            if (i == selected) label.append("▸ ");
            if (!rule.isEnabled()) label.append(tr("off")).append(" ");
            var first = rule.getConditions().isEmpty() ? null : rule.getConditions().getFirst();
            if (first == null || first.getValue().isBlank()) label.append(tr("number", i + 1));
            else {
                if (first.isNegated()) label.append("¬ ");
                label.append(first.getValue());
                if (rule.getConditions().size() > 1) label.append(" +" + (rule.getConditions().size() - 1));
            }
            if (i < counts.length && counts[i] >= 0) label.append(" · ").append(tr("short_count", counts[i]));
            var button = RecipeEditorUi.textButton(label, null, event -> select(index));
            button.textStyle(s -> s.adaptiveWidth(false).textWrap(TextWrap.HOVER_ROLL));
            button.text.layout(l -> l.flex(1).minWidth(0));
            button.text.setOverflowVisible(false);
            button.setId("rule_select_" + index);
            ruleList.addChild(button.layout(l -> l.widthPercent(100).height(20)));
        }
    }

    @Override
    public void screenTick() {
        super.screenTick();
        if (previewAt != 0 && System.currentTimeMillis() >= previewAt) {
            previewAt = 0;
            request.send(project, rules, selected, page, "");
        }
    }

    private void showMatches(CompoundTag result) {
        counts = result.getIntArray("counts");
        refreshList();
        matches.clearAllChildren();
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] < 0 && rules.get(i).isEnabled()) apply.setActive(false);
        }
        if (selected >= counts.length) {
            setStatus(tr("unavailable"));
            return;
        }
        if (counts[selected] < 0) {
            try {
                rules.get(selected).compile(Platform.getFrozenRegistry(), null);
                setStatus(tr("unavailable_condition"));
            } catch (IllegalArgumentException error) {
                setStatus(Component.literal(error.getMessage()));
            }
            return;
        }
        page = result.getInt("page");
        int count = counts[selected];
        setStatus(tr("matches", count));
        var ids = result.getList("ids", Tag.TAG_STRING);
        for (var id : ids) {
            var label = RecipeEditorUi.label(Component.literal(id.getAsString()));
            label.setOverflowVisible(false);
            matches.addChild(label.addClass("rule_match_id").layout(l -> l.widthPercent(100).height(12)));
        }
        if (count > RecipeRemovalPreviewPackets.PAGE_SIZE) {
            int pages = (count - 1) / RecipeRemovalPreviewPackets.PAGE_SIZE + 1;
            var back = new Button().setText(Component.literal("‹")).setOnClick(e -> changePage(-1)).setActive(page > 0);
            var next = new Button().setText(Component.literal("›")).setOnClick(e -> changePage(1)).setActive(page + 1 < pages);
            matches.addChild(RecipeEditorUi.row().layout(l -> l.gapAll(4))
                    .addChildren(back, RecipeEditorUi.label(tr("page", page + 1, pages)), next));
        }
    }

    private void setStatus(Component value) {
        status.setText(value);
        status.style(style -> style.tooltips(value));
    }

    private void changePage(int delta) {
        page += delta;
        request.send(project, rules, selected, page, "");
    }

    @Override
    public void close() {
        request.cancel();
        super.close();
    }
}
