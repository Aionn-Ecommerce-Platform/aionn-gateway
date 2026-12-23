package com.aionn.gateway;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.server.PathContainer;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import org.yaml.snakeyaml.Yaml;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Route parity gate: every controller handler of the ten domain services must be reachable
 * through a gateway route, and every gateway route must point at a known service placeholder
 * (so a typo in {@code gateway-routes.yml} cannot silently black-hole a service).
 *
 * <p>The controller inventory in {@code src/test/resources/route-parity/controller-routes.txt}
 * is a snapshot produced by {@code scripts/generate-route-inventory.py} from the service
 * controllers; regenerate it in the same PR that adds or moves a controller endpoint.
 */
class RouteParityTest {

    private static final Pattern SERVICE_URI =
            Pattern.compile("^\\$\\{AIONN_([A-Z0-9_]+)_URI:lb://aionn-[a-z-]+\\}$");
    private static final Pattern UCP_URI = Pattern.compile("^\\$\\{UCP_URI:https?://[^}]+\\}$");

    private record GatewayRoute(String id, String uri, String path, PathPattern pattern) {
    }

    private record ControllerRoute(String service, String method, String path) {
    }

    private static List<GatewayRoute> gatewayRoutes;
    private static List<ControllerRoute> controllerRoutes;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void load() throws Exception {
        Map<String, Object> root;
        try (InputStream in = RouteParityTest.class.getResourceAsStream("/gateway-routes.yml")) {
            assertThat(in).as("gateway-routes.yml must be on the classpath").isNotNull();
            root = new Yaml().load(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        Map<String, Object> aionn = (Map<String, Object>) root.get("aionn");
        Map<String, Object> gateway = (Map<String, Object>) aionn.get("gateway");
        List<Map<String, Object>> raw = (List<Map<String, Object>>) gateway.get("routes");
        assertThat(raw).isNotEmpty();

        PathPatternParser parser = new PathPatternParser();
        gatewayRoutes = new ArrayList<>();
        for (Map<String, Object> r : raw) {
            String path = String.valueOf(r.get("path"));
            gatewayRoutes.add(new GatewayRoute(String.valueOf(r.get("id")), String.valueOf(r.get("uri")),
                    path, parser.parse(path)));
        }

        controllerRoutes = new ArrayList<>();
        try (InputStream in = RouteParityTest.class.getResourceAsStream("/route-parity/controller-routes.txt");
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.isBlank()) {
                    continue;
                }
                String[] parts = line.split("\\|");
                controllerRoutes.add(new ControllerRoute(parts[0], parts[1], parts[2]));
            }
        }
        assertThat(controllerRoutes).as("controller inventory must not be empty").isNotEmpty();
    }

    private static String concrete(String path) {
        return path.replaceAll("\\{[^}]+\\}", "sample");
    }

    @Test
    void everyControllerHandlerIsReachableThroughAGatewayRoute() {
        List<String> uncovered = new ArrayList<>();
        for (ControllerRoute route : controllerRoutes) {
            PathContainer path = PathContainer.parsePath(concrete(route.path()));
            if (gatewayRoutes.stream().noneMatch(g -> g.pattern().matches(path))) {
                uncovered.add(route.service() + " " + route.method() + " " + route.path());
            }
        }
        assertThat(uncovered)
                .as("controller endpoints without a matching gateway route (regenerate the inventory and add routes)")
                .isEmpty();
    }

    @Test
    void routeIdsAreUnique() {
        List<String> ids = gatewayRoutes.stream().map(GatewayRoute::id).toList();
        assertThat(new LinkedHashSet<>(ids)).as("duplicate route ids in gateway-routes.yml").hasSameSizeAs(ids);
    }

    @Test
    void everyApiRouteTargetsTheServiceNamedInItsId() {
        List<String> problems = new ArrayList<>();
        for (GatewayRoute route : gatewayRoutes) {
            if (!route.path().startsWith("/api/")) {
                continue;
            }
            Matcher m = SERVICE_URI.matcher(route.uri());
            if (!m.matches()) {
                problems.add(route.id() + " -> " + route.uri() + " (not a ${AIONN_<SERVICE>_URI:lb://...} placeholder)");
                continue;
            }
            String uriService = m.group(1).toLowerCase().replace('_', '-');
            String idService = route.id().split("-")[0];
            if (!uriService.equals(idService)) {
                problems.add(route.id() + " -> " + route.uri() + " (id prefix '" + idService + "' != uri service '" + uriService + "')");
            }
        }
        assertThat(problems).as("gateway route -> upstream mismatches").isEmpty();
    }

    @Test
    void ucpRoutesTargetTheUcpAdapter() {
        List<String> problems = new ArrayList<>();
        Set<String> ucpPrefixes = Set.of("/.well-known/ucp", "/ucp/");
        for (GatewayRoute route : gatewayRoutes) {
            boolean isUcp = ucpPrefixes.stream().anyMatch(route.path()::startsWith);
            if (isUcp && !UCP_URI.matcher(route.uri()).matches()) {
                problems.add(route.id() + " -> " + route.uri());
            }
        }
        assertThat(problems).as("UCP routes must target ${UCP_URI:...}").isEmpty();
    }
}
