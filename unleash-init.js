const REPAIR_FEATURE =
    process.env.UNLEASH_REPAIR_FEATURE === "true";

const BASE_URL = process.env.UNLEASH_URL;
const ADMIN_TOKEN = process.env.UNLEASH_ADMIN_API_KEY;
const BACKEND_TOKEN = process.env.UNLEASH_API_KEY;

const PROJECT = "default";
const ENVIRONMENT = "development";
const FEATURE = "chat-file-upload";

const FEATURES_PATH = `/api/admin/projects/${PROJECT}/features`;
const FEATURE_PATH = `${FEATURES_PATH}/${FEATURE}`;
const ENV_PATH = `${FEATURE_PATH}/environments/${ENVIRONMENT}`;

async function request(
    method,
    path,
    token,
    expectedStatuses,
    body
) {
    const headers = {
        Authorization: token
    };

    if (body !== undefined) {
        headers["Content-Type"] = "application/json";
    }

    const response = await fetch(BASE_URL + path, {
        method,
        headers,
        body: body === undefined
            ? undefined
            : JSON.stringify(body),
        signal: AbortSignal.timeout(10000),
        redirect: "error"
    });

    console.log(`${method} ${path}: HTTP ${response.status}`);

    if (!expectedStatuses.includes(response.status)) {
        throw new Error(
            `Unexpected HTTP status: ${response.status}`
        );
    }

    const text = await response.text();

    return {
        status: response.status,
        data: text ? JSON.parse(text) : null
    };
}

async function main() {
    if (!BASE_URL || !ADMIN_TOKEN || !BACKEND_TOKEN) {
        throw new Error("Required environment variables missing");
    }

    console.log("========== UNLEASH INIT ==========");

    // 1. Validate credentials before making changes.

    await request(
        "GET",
        FEATURES_PATH,
        ADMIN_TOKEN,
        [200]
    );

    await request(
        "GET",
        "/api/client/features",
        BACKEND_TOKEN,
        [200]
    );

    await request(
        "GET",
        "/api/admin/projects",
        BACKEND_TOKEN,
        [401, 403]
    );

    // 2. Check whether the feature already exists.

    const feature = await request(
        "GET",
        FEATURE_PATH,
        ADMIN_TOKEN,
        [200, 404]
    );

    const created = feature.status === 404;

    if (created) {
        console.log("FEATURE_NOT_FOUND: creating");

        await request(
            "POST",
            FEATURES_PATH,
            ADMIN_TOKEN,
            [200, 201],
            {
                name: FEATURE,
                description: "Controls chat file uploads",
                type: "release"
            }
        );

        console.log("FEATURE_CREATED");
    } else {
        console.log("FEATURE_ALREADY_EXISTS");
    }

    if (created || REPAIR_FEATURE) {

        if (!created) {
            console.log("FEATURE_REPAIR_MODE: enabled");
        }

        const environment = await request(
            "GET",
            ENV_PATH,
            ADMIN_TOKEN,
            [200]
        );

        if (
            typeof environment.data?.enabled !== "boolean" ||
            !Array.isArray(environment.data?.strategies)
        ) {
            throw new Error("Unexpected environment response");
        }

        if (environment.data.strategies.length === 0) {
            await request(
                "POST",
                `${ENV_PATH}/strategies`,
                ADMIN_TOKEN,
                [200, 201],
                {
                    name: "flexibleRollout",
                    parameters: {
                        rollout: "100",
                        stickiness: "default",
                        groupId: FEATURE
                    },
                    constraints: []
                }
            );

            console.log("DEFAULT_STRATEGY_CREATED");
        } else {
            console.log("EXISTING_STRATEGIES_PRESERVED");
        }

        if (!environment.data.enabled) {
            await request(
                "POST",
                `${ENV_PATH}/on`,
                ADMIN_TOKEN,
                [200, 204]
            );

            console.log("FEATURE_ACTIVATED");
        }

    } else {
        console.log("EXISTING_CONFIGURATION_PRESERVED");
    }

    // 3. Verify environment configuration.

    const environment = await request(
        "GET",
        ENV_PATH,
        ADMIN_TOKEN,
        [200]
    );

    const enabled = environment.data.enabled;
    const strategies = environment.data.strategies;

    if (
        typeof enabled !== "boolean" ||
        !Array.isArray(strategies)
    ) {
        throw new Error("Unexpected environment response");
    }

    console.log("FEATURE_ENABLED:", enabled);
    console.log("STRATEGIES_COUNT:", strategies.length);

    if (
        (created || REPAIR_FEATURE) &&
        (!enabled || strategies.length === 0)
    ) {
        throw new Error("Feature configuration is incomplete");
    }

    // 4. Verify feature visibility through Backend API.

    let clientFeature;

    for (let attempt = 1; attempt <= 15; attempt++) {
        const client = await request(
            "GET",
            "/api/client/features",
            BACKEND_TOKEN,
            [200]
        );

        clientFeature = client.data?.features?.find(
            feature => feature.name === FEATURE
        );

        if (clientFeature && clientFeature.enabled === enabled) {
            break;
        }

        await new Promise(resolve => setTimeout(resolve, 2000));
    }

    if (!clientFeature) {
        throw new Error("Feature not visible through Client API");
    }

    if (clientFeature.enabled !== enabled) {
        throw new Error("Client feature state mismatch");
    }

    console.log("CLIENT_FEATURE_VISIBLE: true");
    console.log("CLIENT_FEATURE_ENABLED:", clientFeature.enabled);

    console.log("UNLEASH_INIT: PASSED");
}

main().catch(error => {
    console.error("UNLEASH_INIT: FAILED");
    console.error("ERROR_TYPE:", error.name);
    process.exitCode = 1;
});