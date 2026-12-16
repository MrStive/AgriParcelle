package cm.domeni.agriparcelle.config;

import cm.domeni.agriparcelle.domain.crop.CropCycleRepository;
import cm.domeni.agriparcelle.domain.crop.CropRepository;
import cm.domeni.agriparcelle.domain.crop.CulturalStageRepository;
import cm.domeni.agriparcelle.domain.crop.StageInputRepository;
import cm.domeni.agriparcelle.domain.crop.StagePhotoRepository;
import cm.domeni.agriparcelle.domain.farm.FarmFactory;
import cm.domeni.agriparcelle.domain.farm.FarmFetcher;
import cm.domeni.agriparcelle.domain.farm.FarmRepository;
import cm.domeni.agriparcelle.domain.farm.FarmUpdater;
import cm.domeni.agriparcelle.domain.farm.impl.FarmFactoryImpl;
import cm.domeni.agriparcelle.domain.farm.impl.FarmFetcherImpl;
import cm.domeni.agriparcelle.domain.farm.impl.FarmUpdaterImpl;
import cm.domeni.agriparcelle.domain.harvest.HarvestRepository;
import cm.domeni.agriparcelle.domain.parcel.ParcelFactory;
import cm.domeni.agriparcelle.domain.parcel.ParcelFetcher;
import cm.domeni.agriparcelle.domain.parcel.ParcelRepository;
import cm.domeni.agriparcelle.domain.parcel.ParcelUpdater;
import cm.domeni.agriparcelle.domain.parcel.impl.ParcelFactoryImpl;
import cm.domeni.agriparcelle.domain.parcel.impl.ParcelFetcherImpl;
import cm.domeni.agriparcelle.domain.parcel.impl.ParcelUpdaterImpl;
import cm.domeni.agriparcelle.domain.user.RefreshTokenRepository;
import cm.domeni.agriparcelle.domain.user.UserFetcher;
import cm.domeni.agriparcelle.domain.user.UserRepository;
import cm.domeni.agriparcelle.domain.user.impl.UserFetcherImpl;
import cm.domeni.agriparcelle.repositories.CropCycleSpringRepository;
import cm.domeni.agriparcelle.repositories.CropSpringRepository;
import cm.domeni.agriparcelle.repositories.CulturalStageSpringRepository;
import cm.domeni.agriparcelle.repositories.FarmSpringRepository;
import cm.domeni.agriparcelle.repositories.HarvestSpringRepository;
import cm.domeni.agriparcelle.repositories.ParcelSpringRepository;
import cm.domeni.agriparcelle.repositories.RefreshTokenSpringRepository;
import cm.domeni.agriparcelle.repositories.StageInputSpringRepository;
import cm.domeni.agriparcelle.repositories.StagePhotoSpringRepository;
import cm.domeni.agriparcelle.repositories.UserSpringRepository;
import cm.domeni.agriparcelle.repositories.impl.CropCycleRepositoryImpl;
import cm.domeni.agriparcelle.repositories.impl.CropRepositoryImpl;
import cm.domeni.agriparcelle.repositories.impl.CulturalStageRepositoryImpl;
import cm.domeni.agriparcelle.repositories.impl.FarmRepositoryImpl;
import cm.domeni.agriparcelle.repositories.impl.HarvestRepositoryImpl;
import cm.domeni.agriparcelle.repositories.impl.ParcelRepositoryImpl;
import cm.domeni.agriparcelle.repositories.impl.RefreshTokenRepositoryImpl;
import cm.domeni.agriparcelle.repositories.impl.StageInputRepositoryImpl;
import cm.domeni.agriparcelle.repositories.impl.StagePhotoRepositoryImpl;
import cm.domeni.agriparcelle.repositories.impl.UserRepositoryImpl;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class AgriParcelleBeans {

  @Bean
  public ParcelFactory parcelFactory(ParcelRepository parcelRepository, Clock clock) {
    return new ParcelFactoryImpl(parcelRepository, clock);
  }

  @Bean
  public ParcelFetcher parcelFetcher(ParcelRepository parcelRepository) {
    return new ParcelFetcherImpl(parcelRepository);
  }

  @Bean
  public ParcelUpdater parcelUpdater(ParcelRepository parcelRepository) {
    return new ParcelUpdaterImpl(parcelRepository);
  }

  @Bean
  public ParcelRepository parcelRepository(ParcelSpringRepository parcelSpringRepository) {
    return new ParcelRepositoryImpl(parcelSpringRepository);
  }

  @Bean
  public UserRepository userRepository(UserSpringRepository userSpringRepository) {
    return new UserRepositoryImpl(userSpringRepository);
  }

  @Bean
  public UserFetcher userFetcher(UserRepository userRepository) {
    return new UserFetcherImpl(userRepository);
  }

  @Bean
  public RefreshTokenRepository refreshTokenRepository(
      RefreshTokenSpringRepository refreshTokenSpringRepository) {
    return new RefreshTokenRepositoryImpl(refreshTokenSpringRepository);
  }

  @Bean
  public FarmRepository farmRepository(FarmSpringRepository farmSpringRepository) {
    return new FarmRepositoryImpl(farmSpringRepository);
  }

  @Bean
  public FarmFactory farmFactory(FarmRepository farmRepository, Clock clock) {
    return new FarmFactoryImpl(farmRepository, clock);
  }

  @Bean
  public FarmFetcher farmFetcher(FarmRepository farmRepository) {
    return new FarmFetcherImpl(farmRepository);
  }

  @Bean
  public FarmUpdater farmUpdater(FarmRepository farmRepository) {
    return new FarmUpdaterImpl(farmRepository);
  }

  @Bean
  public CropRepository cropRepository(CropSpringRepository cropSpringRepository) {
    return new CropRepositoryImpl(cropSpringRepository);
  }

  @Bean
  public CropCycleRepository cropCycleRepository(
      CropCycleSpringRepository cropCycleSpringRepository) {
    return new CropCycleRepositoryImpl(cropCycleSpringRepository);
  }

  @Bean
  public CulturalStageRepository culturalStageRepository(
      CulturalStageSpringRepository culturalStageSpringRepository) {
    return new CulturalStageRepositoryImpl(culturalStageSpringRepository);
  }

  @Bean
  public StageInputRepository stageInputRepository(
      StageInputSpringRepository stageInputSpringRepository) {
    return new StageInputRepositoryImpl(stageInputSpringRepository);
  }

  @Bean
  public StagePhotoRepository stagePhotoRepository(
      StagePhotoSpringRepository stagePhotoSpringRepository) {
    return new StagePhotoRepositoryImpl(stagePhotoSpringRepository);
  }

  @Bean
  public HarvestRepository harvestRepository(HarvestSpringRepository harvestSpringRepository) {
    return new HarvestRepositoryImpl(harvestSpringRepository);
  }

  @Bean
  public PasswordEncoder passwordEncoder(JwtSecurityProperties properties) {
    return new Argon2PasswordEncoder(
        properties.argon2SaltLength(),
        properties.argon2HashLength(),
        properties.argon2Parallelism(),
        properties.argon2Memory(),
        properties.argon2Iterations());
  }

  @Bean
  public Clock systemClock() {
    return Clock.systemUTC();
  }
}
