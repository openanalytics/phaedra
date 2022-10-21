package eu.openanalytics.phaedra.ui.plate.grid.layer;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.eclipse.swt.graphics.GC;

import eu.openanalytics.phaedra.base.ui.gridviewer.widget.GridCell;
import eu.openanalytics.phaedra.base.ui.gridviewer.widget.render.BaseGridCellRenderer;
import eu.openanalytics.phaedra.base.ui.gridviewer.widget.render.IGridCellRenderer;
import eu.openanalytics.phaedra.base.ui.util.misc.ColorCache;
import eu.openanalytics.phaedra.base.util.misc.ColorStore;
import eu.openanalytics.phaedra.calculation.CalculationService;
import eu.openanalytics.phaedra.calculation.ClassificationService;
import eu.openanalytics.phaedra.model.plate.vo.Well;
import eu.openanalytics.phaedra.model.protocol.ProtocolService;
import eu.openanalytics.phaedra.model.protocol.util.ProtocolUtils;
import eu.openanalytics.phaedra.model.protocol.vo.Feature;
import eu.openanalytics.phaedra.model.protocol.vo.FeatureClass;
import eu.openanalytics.phaedra.model.protocol.vo.ProtocolClass;
import eu.openanalytics.phaedra.ui.plate.grid.PlatesLayer;
import eu.openanalytics.phaedra.ui.protocol.calculation.RulesetRenderStyle;
import eu.openanalytics.phaedra.ui.protocol.provider.IFeatureProvider;

public class ClassificationLayer extends PlatesLayer {
	List<Feature> fcFeatures;
	Feature currentFeature;

	@Override
	public String getName() {
		return "Calssifications";
	}

	@Override
	protected void doInitialize() {
		fcFeatures = null;
		currentFeature = null;
		update(null, null);
	}

	@Override
	public IGridCellRenderer createRenderer() {
		return new CalassificationRenderer();
	}

	@Override
	public void update(GridCell cell, Object modelObject) {
		if (!hasPlates() || !isEnabled()) return;

		List<Feature> allFeatures = ProtocolUtils.getFeatures(getPlate());
		fcFeatures = allFeatures.stream().filter(f -> !f.getFeatureClasses().isEmpty()).collect(Collectors.toList());
		
		IFeatureProvider provider = ((IFeatureProvider) getLayerSupport().getAttribute("featureProvider"));
		currentFeature = provider.getCurrentFeature();
	}
	
	@Override
	public void dispose() {
		super.dispose();
	}

	private class CalassificationRenderer extends BaseGridCellRenderer {
		private ColorStore colorStore;
		
		public CalassificationRenderer() {
			colorStore = new ColorStore();
		}

		@Override
		public void render(GridCell cell, GC gc, int x, int y, int w, int h) {
			if (!isEnabled() || !hasPlates()) return;
			
			Well well = (Well) cell.getData();
			List<FeatureClass> featureClasses = getAllFeatureClasses(well,	fcFeatures);
			
			for (FeatureClass fc : featureClasses) {
				if (currentFeature.getCurveSettings().containsKey("excludClasses") 
						&& currentFeature.getCurveSettings().get("excludClasses").contains(String.valueOf(fc.getId()))) {
					RulesetRenderStyle style = RulesetRenderStyle.valueOf(fc.getSymbol());
					gc.setForeground(ColorCache.get(fc.getRgbColor()));
					gc.setLineWidth(2);
					style.renderImage(gc, x+(w/2), y+(h/2), w/4);
				}
			}
		}
	}
	
	private List<FeatureClass> getAllFeatureClasses(Well well, List<Feature> featuresWithFeatureClass) {
		List<FeatureClass> featureClasses = new ArrayList<FeatureClass>();
		for (Feature fcFeature: featuresWithFeatureClass) {
			featureClasses.addAll(ClassificationService.getInstance().getFeatureClasses(well, fcFeature));
		}
		return featureClasses;
	}
}
