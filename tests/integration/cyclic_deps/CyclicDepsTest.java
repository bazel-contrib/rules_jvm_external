package com.jvm.external.cyclic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import com.google.protobuf.StringValue;
import io.grpc.LoadBalancerProvider;
import io.grpc.LoadBalancerRegistry;
import io.grpc.internal.PickFirstLoadBalancerProvider;
import io.grpc.protobuf.services.HealthStatusManager;
import io.grpc.util.OutlierDetectionLoadBalancerProvider;
import org.junit.Test;

public class CyclicDepsTest {

  @Test
  public void loadBalancerProvidersFromBothSidesOfCycleAreRegistered() {
    LoadBalancerRegistry registry = LoadBalancerRegistry.getDefaultRegistry();

    LoadBalancerProvider pickFirst = registry.getProvider("pick_first");
    LoadBalancerProvider roundRobin = registry.getProvider("round_robin");
    LoadBalancerProvider outlierDetection = registry.getProvider("outlier_detection_experimental");

    assertNotNull("Expected pick_first provider from io.grpc:grpc-core", pickFirst);
    assertNotNull("Expected round_robin provider from io.grpc:grpc-util", roundRobin);
    assertNotNull(
        "Expected outlier_detection_experimental provider from io.grpc:grpc-util",
        outlierDetection);
  }

  @Test
  public void classesAcrossCyclicGrpcArtifactsAndProtobufCompileAndRun() {
    PickFirstLoadBalancerProvider coreProvider = new PickFirstLoadBalancerProvider();
    OutlierDetectionLoadBalancerProvider utilProvider = new OutlierDetectionLoadBalancerProvider();
    HealthStatusManager healthStatusManager = new HealthStatusManager();
    StringValue value = StringValue.of("cyclic-deps-ok");

    assertEquals("pick_first", coreProvider.getPolicyName());
    assertEquals("outlier_detection_experimental", utilProvider.getPolicyName());
    assertNotNull(healthStatusManager.getHealthService());
    assertEquals("cyclic-deps-ok", value.getValue());
  }
}
