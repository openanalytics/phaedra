package eu.openanalytics.phaedra.datacapture.store.persist;

import java.io.File;
import java.io.IOException;

import eu.openanalytics.phaedra.base.environment.Screening;
import eu.openanalytics.phaedra.base.fs.store.IFileStore;
import eu.openanalytics.phaedra.base.util.io.FileUtils;
import eu.openanalytics.phaedra.datacapture.DataCaptureException;
import eu.openanalytics.phaedra.datacapture.store.DefaultDataCaptureStore;
import eu.openanalytics.phaedra.model.plate.PlateService;
import eu.openanalytics.phaedra.model.plate.vo.Plate;

public class ImageDataPersistor implements IDataPersistor {

	private boolean hasImageData = false;
	
	@Override
	public void persist(IFileStore store, Plate plate) throws DataCaptureException, IOException {
		String imagePath = store.readStringValue(DefaultDataCaptureStore.KEY_IMAGE_PATH);
		hasImageData = (imagePath != null && new File(imagePath).isFile());
		
		if (hasImageData) {
			String ext = FileUtils.getExtension(imagePath);
			String destination = PlateService.getInstance().getPlateFSPath(plate) + "/" + plate.getId() + "." + ext;
			Screening.getEnvironment().getFileServer().putContents(destination, new File(imagePath));
			FileUtils.deleteRecursive(imagePath);
		}
	}
	
	@Override
	public void postPersist(Plate plate) throws DataCaptureException, IOException {
		if (hasImageData) plate.setImageAvailable(true);
	}
}
