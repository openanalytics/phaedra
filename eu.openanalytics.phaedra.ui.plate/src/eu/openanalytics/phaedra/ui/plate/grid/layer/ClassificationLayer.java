package eu.openanalytics.phaedra.ui.plate.grid.layer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.eclipse.swt.graphics.GC;

import eu.openanalytics.phaedra.base.ui.gridviewer.widget.GridCell;
import eu.openanalytics.phaedra.base.ui.gridviewer.widget.render.BaseGridCellRenderer;
import eu.openanalytics.phaedra.base.ui.gridviewer.widget.render.IGridCellRenderer;
import eu.openanalytics.phaedra.base.ui.util.misc.ColorCache;
import eu.openanalytics.phaedra.calculation.ClassificationService;
import eu.openanalytics.phaedra.model.plate.vo.Well;
import eu.openanalytics.phaedra.model.protocol.util.ProtocolUtils;
import eu.openanalytics.phaedra.model.protocol.vo.Feature;
import eu.openanalytics.phaedra.model.protocol.vo.FeatureClass;
import eu.openanalytics.phaedra.ui.plate.grid.PlatesLayer;
import eu.openanalytics.phaedra.ui.protocol.calculation.RulesetRenderStyle;
import eu.openanalytics.phaedra.ui.protocol.provider.IFeatureProvider;

public class ClassificationLayer extends PlatesLayer {
	
	private Feature currentFeature;
	private Map<Well, List<FeatureClass>> featureClassesPerWell;
	private String excludedClasses;
	
	@Override
	public String getName() {
		return "Classifications";
	}

	@Override
	protected void doInitialize() {
		currentFeature = null;
		featureClassesPerWell = new HashMap<>();
		
		List<Feature> allFeatures = ProtocolUtils.getFeatures(getPlate());
		List<Feature> featuresWithClasses = allFeatures.stream().filter(f -> !f.getFeatureClasses().isEmpty()).collect(Collectors.toList());
		
		for (Well well: getPlate().getWells()) {
			List<FeatureClass> featureClasses = new ArrayList<FeatureClass>();
			for (Feature feature: featuresWithClasses) {
				featureClasses.addAll(ClassificationService.getInstance().getFeatureClasses(well, feature));
			}
			featureClassesPerWell.put(well, featureClasses);
		}
	}

	@Override
	public IGridCellRenderer createRenderer() {
		return new ClassificationRenderer();
	}

	@Override
	public void update(GridCell cell, Object modelObject) {
		if (!hasPlates() || !isEnabled()) return;

		IFeatureProvider provider = ((IFeatureProvider) getLayerSupport().getAttribute("featureProvider"));
		currentFeature = provider.getCurrentFeature();
		
		if (currentFeature != null) {
			excludedClasses = currentFeature.getCurveSettings().get("excludClasses"); //TODO typo
		}
	}
	
	@Override
	public void dispose() {
		super.dispose();
	}

	private class ClassificationRenderer extends BaseGridCellRenderer {
		@Override
		public void render(GridCell cell, GC gc, int x, int y, int w, int h) {
			if (!isEnabled() || !hasPlates()) return;
			if (excludedClasses == null || excludedClasses.isEmpty()) return;
			
			Well well = (Well) cell.getData();
			List<FeatureClass> featureClasses = featureClassesPerWell.get(well);
			if (featureClasses == null || featureClasses.isEmpty()) return;
			
			for (FeatureClass fc : featureClasses) {
				if (excludedClasses.contains(String.valueOf(fc.getId()))) {
					RulesetRenderStyle style = RulesetRenderStyle.valueOf(fc.getSymbol());
					gc.setForeground(ColorCache.get(fc.getRgbColor()));
					gc.setLineWidth(2);
					style.renderImage(gc, x+(w/2), y+(h/2), w/4);
				}
			}
		}
	}
}
