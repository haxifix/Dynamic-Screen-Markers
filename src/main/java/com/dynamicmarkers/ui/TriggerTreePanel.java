package com.dynamicmarkers.ui;

import com.dynamicmarkers.DynamicMarkersPlugin;
import com.dynamicmarkers.ScreenMarkerOverlay;
import com.dynamicmarkers.TriggerEngine;
import com.dynamicmarkers.MarkerGroup;
import java.awt.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.*;
import javax.swing.border.*;
import net.runelite.api.Skill;
import net.runelite.client.ui.ColorScheme;

/** An expandable tree: one trigger node with ordered effect children. */
final class TriggerTreePanel extends JPanel {
    private final DynamicMarkersPlugin plugin;
    private final ScreenMarkerOverlay marker;
    private final DynamicMarkersPluginPanel parent;
    private boolean rebuilding;

    TriggerTreePanel(DynamicMarkersPlugin plugin,ScreenMarkerOverlay marker,DynamicMarkersPluginPanel parent) {
        this.plugin=plugin;this.marker=marker;this.parent=parent;
        setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));
        setBackground(ColorScheme.DARKER_GRAY_COLOR);
        setBorder(new EmptyBorder(0,7,7,7));
        rebuild();
    }
    private JButton button(String text,String tooltip,Runnable action){
        JButton b=new JButton(text);
        b.setMargin(new Insets(2,4,2,4));
        b.setToolTipText(tooltip);
        b.addActionListener(e->action.run());
        return b;
    }
    private JPanel column(){
        JPanel p=new JPanel();p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS));p.setOpaque(false);
        return p;
    }
    private JPanel row(){
        JPanel p=new JPanel(new FlowLayout(FlowLayout.LEFT,3,1));p.setOpaque(false);
        return p;
    }
    private void addLine(JPanel p,JComponent c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(c);
    }
    private void compact(JComponent c){
        c.setMinimumSize(new Dimension(0,c.getPreferredSize().height));
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE,c.getPreferredSize().height));
    }
    private void save(){if(!rebuilding)plugin.updateConfig();}
    private void saveRebuild(){plugin.updateConfig();rebuild();}
    private List<TriggerEngine.Rule> rules(){return marker.getMarker().getRules();}

    void rebuild(){
        rebuilding=true;removeAll();
        if(!plugin.getMarkerGroups().isEmpty()){
            List<GroupChoice> choices=new ArrayList<>();
            choices.add(new GroupChoice(null));
            for(MarkerGroup group:plugin.getMarkerGroups())choices.add(new GroupChoice(group));
            JComboBox<GroupChoice> groups=new JComboBox<>(choices.toArray(new GroupChoice[0]));
            for(GroupChoice choice:choices)if(java.util.Objects.equals(choice.id,marker.getMarker().getGroupId()))groups.setSelectedItem(choice);
            groups.setToolTipText("Move marker to group or Ungrouped");
            groups.setEnabled(!plugin.isAttachingWidget());
            groups.addActionListener(e->{GroupChoice choice=(GroupChoice)groups.getSelectedItem();
                if(choice!=null&&!java.util.Objects.equals(choice.id,marker.getMarker().getGroupId()))
                    plugin.moveMarkers(Collections.singletonList(marker.getMarker()),choice.id);
            });
            addLine(this,new JLabel("Group"));compact(groups);addLine(this,groups);
            add(Box.createVerticalStrut(5));
        }
        if(marker.getMarker().getWorldAnchor()!=null){
            String type;
            switch(marker.getMarker().getWorldAnchor().getKind()){
                case NPC:type="Following NPC";break;
                case OBJECT:type="Following object";break;
                default:type="Ground tile";break;
            }
            JLabel description=new JLabel(type);
            description.setToolTipText("World-space marker; delete the marker to remove its anchor.");
            addLine(this,description);
        } else if(marker.getMarker().isAnchored()){
            JPanel anchor=row();
            JLabel description=new JLabel(marker.getMarker().getAnchorItemId()!=null?"Following item":"Following widget");
            if(marker.getMarker().getAnchorItemId()!=null)description.setToolTipText((marker.getMarker().isBankItemAnchor()?"Bank item ID: ":"Inventory item ID: ")+marker.getMarker().getAnchorItemId());
            anchor.add(description);
            anchor.add(button("Detach","Return to original placement",()->plugin.detach(marker)));
            addLine(this,anchor);
        } else {
            JPanel anchor=row();
            JLabel description=new JLabel("Follow widget or item");
            description.setFont(net.runelite.client.ui.FontManager.getRunescapeSmallFont());
            anchor.add(description);
            JButton attach=button("Attach","Select a widget, inventory item, or bank item for this marker to follow",()->parent.beginAttachment(marker));
            attach.setEnabled(!plugin.isCreatingScreenMarker());
            anchor.add(attach);
            addLine(this,anchor);
        }
        JPanel head=new JPanel(new BorderLayout());head.setOpaque(false);
        JLabel heading=new JLabel("Triggers");heading.setFont(heading.getFont().deriveFont(Font.BOLD));
        head.add(heading,BorderLayout.WEST);
        head.add(button("+ Trigger","Add a trigger",()->{rules().add(new TriggerEngine.Rule());saveRebuild();}),BorderLayout.EAST);
        addLine(this,head);add(Box.createVerticalStrut(4));
        if(rules().isEmpty()){
            JLabel empty=new JLabel("No triggers");empty.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
            addLine(this,empty);
        }
        for(TriggerEngine.Rule rule:new ArrayList<>(rules())){
            addLine(this,triggerNode(rule));
            add(Box.createVerticalStrut(6));
        }
        rebuilding=false;revalidate();repaint();
    }
    private JPanel triggerNode(TriggerEngine.Rule rule){
        JPanel node=column();
        node.setBackground(ColorScheme.DARK_GRAY_COLOR);node.setOpaque(true);
        node.setBorder(new CompoundBorder(new MatteBorder(0,2,0,0,ColorScheme.LIGHT_GRAY_COLOR.darker()),new EmptyBorder(4,5,4,3)));
        JPanel title=new JPanel(new BorderLayout());title.setOpaque(false);
        JCheckBox enabled=new JCheckBox();enabled.setOpaque(false);enabled.setSelected(rule.enabled);
        enabled.setToolTipText("Enable/disable trigger");enabled.addActionListener(e->{rule.enabled=enabled.isSelected();if(!rule.enabled)plugin.cancelRule(rule);save();});
        title.add(enabled,BorderLayout.WEST);
        boolean hasTab=plugin.canUseTabTriggers(marker.getMarker());
        boolean paused=rule.trigger.isTabTrigger()&&!hasTab;
        JComboBox<TriggerEngine.Trigger> types=new JComboBox<>(TriggerEngine.Trigger.options(hasTab));
        types.setSelectedItem(paused?null:rule.trigger);types.setToolTipText("Trigger");
        types.addActionListener(e->{
            TriggerEngine.Trigger selected=(TriggerEngine.Trigger)types.getSelectedItem();
            if(selected!=null){plugin.cancelRule(rule);rule.trigger=selected;saveRebuild();}
        });
        title.add(types,BorderLayout.CENTER);
        title.add(button("×","Remove trigger and effects",()->{plugin.cancelRule(rule);rules().remove(rule);saveRebuild();}),BorderLayout.EAST);
        addLine(node,title);
        if(paused){
            JLabel notice=new JLabel(rule.trigger+" — paused");notice.setToolTipText("Assign a tab-specific group to reactivate this trigger.");
            addLine(node,notice);
        }
        if(rule.trigger==TriggerEngine.Trigger.XP){
            String[] skills=new String[Skill.values().length+1];skills[0]="ANY";
            for(int i=0;i<Skill.values().length;i++)skills[i+1]=Skill.values()[i].name();
            JComboBox<String> skill=new JComboBox<>(skills);skill.setSelectedItem(rule.skill);
            skill.addActionListener(e->{rule.skill=(String)skill.getSelectedItem();save();});
            addLine(node,new JLabel("XP skill"));compact(skill);addLine(node,skill);
            JSpinner min=new JSpinner(new SpinnerNumberModel(Math.max(1,rule.minXp),1,Integer.MAX_VALUE,1));
            min.addChangeListener(e->{rule.minXp=(Integer)min.getValue();save();});
            addLine(node,new JLabel("Minimum XP gain"));compact(min);addLine(node,min);
        }
        if(rule.trigger==TriggerEngine.Trigger.PLAYER_IDLE){
            JSpinner ticks=new JSpinner(new SpinnerNumberModel(rule.getIdleTicks(),1,Integer.MAX_VALUE,1));
            ticks.setToolTipText("Fire once after this many consecutive player idle game ticks");
            ticks.addChangeListener(e->{rule.idleTicks=(Integer)ticks.getValue();plugin.resetIdleRule(rule);save();});
            addLine(node,new JLabel("Idle game ticks (1 or more)"));compact(ticks);addLine(node,ticks);
        }
        JPanel children=column();children.setBorder(new CompoundBorder(new MatteBorder(0,1,0,0,ColorScheme.LIGHT_GRAY_COLOR.darker()),new EmptyBorder(2,7,1,0)));
        for(int i=0;i<rule.effects.size();i++){
            addLine(children,effectNode(rule,rule.effects.get(i),i));children.add(Box.createVerticalStrut(5));
        }
        JPanel actions=row();
        actions.add(button("+ Effect","Append an effect to this trigger",()->{
            TriggerEngine.Effect effect=new TriggerEngine.Effect();effect.target=marker.getMarker().getId();
            rule.effects.add(effect);saveRebuild();
        }));
        JButton test=button("Test","Run this trigger's saved effects",()->plugin.testRule(rule));
        test.setEnabled(!paused);actions.add(test);
        addLine(children,actions);
        addLine(node,children);return node;
    }
    private JPanel effectNode(TriggerEngine.Rule rule,TriggerEngine.Effect effect,int index){
        JPanel item=column();
        JPanel header=new JPanel(new BorderLayout(2,0));header.setOpaque(false);
        JLabel branch=new JLabel("└ "+(index+1));header.add(branch,BorderLayout.WEST);
        JComboBox<TriggerEngine.EffectType> effectType=new JComboBox<>(TriggerEngine.EffectType.options(!plugin.getMarkerGroups().isEmpty()));
        effectType.setSelectedItem(effect.type);
        effectType.addActionListener(e->{
            TriggerEngine.EffectType selected=(TriggerEngine.EffectType)effectType.getSelectedItem();
            if(selected==TriggerEngine.EffectType.FILL_COLOR && effect.type!=selected) {
                effect.color=(effect.color&0x00ffffff)|0x4b000000;
            }
            if(selected==null)return;
            boolean wasGroup=effect.type.requiresGroupTarget();
            if(selected.requiresGroupTarget()&&(!wasGroup||plugin.getGroup(effect.target)==null)){
                MarkerGroup group=plugin.getGroup(marker.getMarker().getGroupId());
                if(group==null&&!plugin.getMarkerGroups().isEmpty())group=plugin.getMarkerGroups().get(0);
                if(group==null)return;
                effect.target=group.getId();
            } else if(selected.requiresMarkerTarget()&&(wasGroup||plugin.find(effect.target)==null)){
                effect.target=marker.getMarker().getId();
            }
            effect.type=selected;
            saveRebuild();
        });
        header.add(effectType,BorderLayout.CENTER);
        addLine(item,header);
        if(effect.type==TriggerEngine.EffectType.WAIT){
            addLine(item,new JLabel("Game ticks (1 or more)"));
            JSpinner ticks=new JSpinner(new SpinnerNumberModel(Math.max(1,effect.ticks),1,Integer.MAX_VALUE,1));
            ticks.setToolTipText("Wait this many game ticks before the next effect");
            ticks.addChangeListener(e->{effect.ticks=(Integer)ticks.getValue();save();});
            compact(ticks);addLine(item,ticks);
        } else if(effect.type.requiresGroupTarget()){
            JComboBox<MarkerGroup> target=new JComboBox<>(plugin.getMarkerGroups().toArray(new MarkerGroup[0]));
            target.setSelectedItem(plugin.getGroup(effect.target));
            target.setToolTipText("Target group");
            target.addActionListener(e->{MarkerGroup group=(MarkerGroup)target.getSelectedItem();
                if(group!=null){effect.target=group.getId();save();}
            });
            compact(target);addLine(item,target);
        } else {
            List<Target> targets=new ArrayList<>();
            for(ScreenMarkerOverlay o:plugin.getScreenMarkers())targets.add(new Target(o));
            JComboBox<Target> target=new JComboBox<>(targets.toArray(new Target[0]));
            for(Target t:targets)if(t.id==effect.target)target.setSelectedItem(t);
            target.setToolTipText("Target marker");
            target.addActionListener(e->{Target t=(Target)target.getSelectedItem();if(t!=null){effect.target=t.id;save();}});
            compact(target);addLine(item,target);
        }
        JPanel controls=row();
        JButton up=button("↑","Move effect earlier",()->{Collections.swap(rule.effects,index,index-1);saveRebuild();});
        up.setEnabled(index>0);controls.add(up);
        JButton down=button("↓","Move effect later",()->{Collections.swap(rule.effects,index,index+1);saveRebuild();});
        down.setEnabled(index+1<rule.effects.size());controls.add(down);
        controls.add(button("×","Remove effect",()->{rule.effects.remove(effect);saveRebuild();}));
        if(effect.type==TriggerEngine.EffectType.COLOR || effect.type==TriggerEngine.EffectType.FILL_COLOR){
            boolean fill=effect.type==TriggerEngine.EffectType.FILL_COLOR;
            JButton color=button("Color",fill?"Choose temporary fill color":"Choose temporary border color",()->{
                Color c=JColorChooser.showDialog(this,fill?"Effect fill color":"Effect border color",new Color(effect.color,true));
                if(c!=null){
                    effect.color=fill?(effect.color&0xff000000)|(c.getRGB()&0x00ffffff):c.getRGB();
                    saveRebuild();
                }
            });
            color.setForeground(new Color(effect.color&0xffffff));controls.add(color);
        }
        addLine(item,controls);
        if(effect.type==TriggerEngine.EffectType.FILL_COLOR){
            addLine(item,new JLabel("Fill opacity (0–255)"));
            JSpinner opacity=new JSpinner(new SpinnerNumberModel((effect.color>>>24)&255,0,255,1));
            opacity.setToolTipText("0 = transparent, 255 = opaque");
            opacity.addChangeListener(e->{
                effect.color=(effect.color&0x00ffffff)|(((Integer)opacity.getValue())<<24);
                save();
            });
            compact(opacity);addLine(item,opacity);
        }
        return item;
    }
    private static final class GroupChoice{
        final Long id;final String name;
        GroupChoice(MarkerGroup group){id=group==null?null:group.getId();name=group==null?"Ungrouped":group.getName();}
        @Override public String toString(){return name;}
    }
    private static final class Target {
        final ScreenMarkerOverlay overlay;final long id;
        Target(ScreenMarkerOverlay overlay){this.overlay=overlay;id=overlay.getMarker().getId();}
        @Override public String toString(){return overlay.getMarker().getName();}
    }
}
