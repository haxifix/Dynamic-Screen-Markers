package com.dynamicmarkers.ui;

import com.dynamicmarkers.DynamicMarkersPlugin;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Insets;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.util.ImageUtil;

/** Named preset selector and explicit snapshot management. */
final class PresetPanel extends JPanel {
    private static final class Choice {
        final String name;
        Choice(String name){this.name=name;}
        @Override public String toString(){return name==null?"Unsaved configuration":name;}
    }

    private final DynamicMarkersPlugin plugin;
    private final JComboBox<Choice> selector=new JComboBox<>();
    private final JButton save=new JButton("Save");
    private final JButton saveAs=new JButton("Save as");
    private final JButton create=new JButton("New");
    private final JButton delete=new JButton(new ImageIcon(ImageUtil.loadImageResource(
        DynamicMarkersPlugin.class,"delete_icon.png")));
    private boolean refreshing;

    PresetPanel(DynamicMarkersPlugin plugin){
        this.plugin=plugin;
        setLayout(new BorderLayout(0,4));
        setBorder(new EmptyBorder(6,0,6,0));
        selector.setToolTipText("Load a saved marker configuration");
        selector.setPrototypeDisplayValue(new Choice("Unsaved configuration"));
        selector.setMinimumSize(new Dimension(0,selector.getPreferredSize().height));
        selector.addActionListener(e->{
            if(refreshing)return;
            Choice choice=(Choice)selector.getSelectedItem();
            if(choice!=null&&choice.name!=null){
                switchTo(choice.name);
            }
        });
        delete.setToolTipText("Delete selected saved configuration (keep current markers)");
        delete.getAccessibleContext().setAccessibleName("Delete saved configuration");
        delete.setMargin(new Insets(2,3,2,3));
        delete.addActionListener(e->deleteCurrent());
        JPanel selectRow=new JPanel(new BorderLayout(3,0));
        selectRow.add(selector,BorderLayout.CENTER);selectRow.add(delete,BorderLayout.EAST);
        add(selectRow,BorderLayout.NORTH);
        JPanel actions=new JPanel(new GridLayout(1,3,3,0));
        save.setToolTipText("Save changes to the current configuration");
        saveAs.setToolTipText("Save current markers as a new named configuration");
        create.setToolTipText("Start a new empty configuration");
        for(JButton b:new JButton[]{save,saveAs,create}){b.setMargin(new Insets(2,2,2,2));actions.add(b);}
        save.addActionListener(e->saveCurrent());
        saveAs.addActionListener(e->saveAs());
        create.addActionListener(e->switchTo(null));
        add(actions,BorderLayout.CENTER);
        refresh();
    }

    void refresh(){
        refreshing=true;
        try{
            selector.removeAllItems();
            String active=plugin.getActivePreset();
            if(active==null)selector.addItem(new Choice(null));
            for(String name:plugin.getPresetNames()){
                Choice choice=new Choice(name);selector.addItem(choice);
                if(name.equals(active))selector.setSelectedItem(choice);
            }
            if(active==null)selector.setSelectedIndex(0);
            boolean enabled=plugin.canManagePresets();
            selector.setEnabled(enabled);save.setEnabled(enabled);saveAs.setEnabled(enabled);
            create.setEnabled(enabled);delete.setEnabled(enabled&&active!=null);
            selector.setToolTipText(plugin.getPresetError()==null?"Load a saved marker configuration":plugin.getPresetError());
        }finally{refreshing=false;}
    }

    private boolean saveCurrent(){
        String name=plugin.getActivePreset();
        if(name==null)return saveAs();
        try{plugin.savePreset(name,true);refresh();return true;}
        catch(RuntimeException ex){showError(ex);return false;}
    }

    private boolean saveAs(){
        int token=plugin.getConfigurationGeneration();
        String input=JOptionPane.showInputDialog(this,"Configuration name",
            plugin.getActivePreset()==null?"New configuration":plugin.getActivePreset()+" copy");
        if(input==null||token!=plugin.getConfigurationGeneration())return false;
        String name=input.trim();
        boolean exists=plugin.getPresetNames().contains(name);
        if(exists&&JOptionPane.showConfirmDialog(this,"Replace the saved configuration \""+name+"\"?",
            "Overwrite configuration",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return false;
        if(token!=plugin.getConfigurationGeneration())return false;
        try{plugin.savePreset(name,exists);refresh();return true;}
        catch(RuntimeException ex){showError(ex);return false;}
    }

    private boolean confirmSwitch(){
        if(!plugin.hasUnsavedPresetChanges())return true;
        int token=plugin.getConfigurationGeneration();
        Object[] choices={"Save & switch","Discard changes","Cancel"};
        int result=JOptionPane.showOptionDialog(this,"The current configuration has unsaved changes.",
            "Switch configuration",JOptionPane.DEFAULT_OPTION,JOptionPane.WARNING_MESSAGE,null,choices,choices[0]);
        return token==plugin.getConfigurationGeneration()&&(result==1||(result==0&&saveCurrent()));
    }

    private void switchTo(String name){
        try{
            int token=plugin.getConfigurationGeneration();
            if(plugin.canManagePresets()&&confirmSwitch()&&token==plugin.getConfigurationGeneration())plugin.loadPreset(name);
        }catch(RuntimeException ex){showError(ex);}
        finally{refresh();}
    }

    private void deleteCurrent(){
        String name=plugin.getActivePreset();
        if(name==null)return;
        int token=plugin.getConfigurationGeneration();
        if(JOptionPane.showConfirmDialog(this,"Delete saved configuration \""+name+"\"?\nThe current markers will remain open.",
            "Delete configuration",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
        if(token!=plugin.getConfigurationGeneration())return;
        try{plugin.deletePreset(name);refresh();}
        catch(RuntimeException ex){showError(ex);}
    }

    private JFileChooser configurationChooser(){
        JFileChooser chooser=new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new FileNameExtensionFilter("Dynamic Screen Markers JSON (*.json)","json"));
        return chooser;
    }

    void exportConfiguration(){
        if(!plugin.canManagePresets())return;
        int token=plugin.getConfigurationGeneration();
        JFileChooser chooser=configurationChooser();
        chooser.setDialogTitle("Export current marker configuration");
        String name=plugin.getActivePreset()==null?"dynamic-markers":plugin.getActivePreset();
        String filename=name.replaceAll("[^a-zA-Z0-9._ -]","_");
        chooser.setSelectedFile(new File(filename+".json"));
        if(chooser.showSaveDialog(this)!=JFileChooser.APPROVE_OPTION||token!=plugin.getConfigurationGeneration())return;
        File file=chooser.getSelectedFile();
        if(!file.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".json"))
            file=new File(file.getParentFile(),file.getName()+".json");
        Path path=file.toPath();
        boolean overwrite=Files.exists(path);
        if(overwrite&&JOptionPane.showConfirmDialog(this,"Replace the existing JSON file?",
            "Export configuration",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
        if(token!=plugin.getConfigurationGeneration())return;
        try{
            plugin.exportConfiguration(path,overwrite);
            JOptionPane.showMessageDialog(this,"Current configuration exported to:\n"+path.toAbsolutePath(),
                "Export configuration",JOptionPane.INFORMATION_MESSAGE);
        }catch(IOException|RuntimeException ex){showError(ex);}
    }

    void importConfiguration(){
        if(!plugin.canManagePresets())return;
        int token=plugin.getConfigurationGeneration();
        JFileChooser chooser=configurationChooser();
        chooser.setDialogTitle("Import a marker configuration");
        if(chooser.showOpenDialog(this)!=JFileChooser.APPROVE_OPTION||token!=plugin.getConfigurationGeneration())return;
        try{
            String name=plugin.importConfiguration(chooser.getSelectedFile().toPath());
            refresh();
            int result=JOptionPane.showConfirmDialog(this,"Imported as \""+name+"\". Load it now?\n"
                +"You can also select it later from the configuration dropdown.",
                "Import configuration",JOptionPane.YES_NO_OPTION);
            if(result==JOptionPane.YES_OPTION&&token==plugin.getConfigurationGeneration())switchTo(name);
        }catch(IOException|RuntimeException ex){showError(ex);}
    }

    private void showError(Exception ex){
        String message=ex.getMessage();
        JOptionPane.showMessageDialog(this,message==null?"Configuration operation failed.":message,
            "Marker configurations",JOptionPane.ERROR_MESSAGE);
    }
}
