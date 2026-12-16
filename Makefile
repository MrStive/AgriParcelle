SHELL := /bin/bash

BACKEND := backend
WEB := web
MOBILE := mobile
COMPOSE := docker compose

.DEFAULT_GOAL := help

.PHONY: help
help: ## Show the available targets
	@awk 'BEGIN {FS = ":.*?## "} /^[a-zA-Z0-9_.-]+:.*?## / {printf "\033[36m%-22s\033[0m %s\n", $$1, $$2}' $(MAKEFILE_LIST)

# ---------------------------------------------------------------------------
# Global
# ---------------------------------------------------------------------------

.PHONY: install
install: web-install mobile-install ## Install web and mobile dependencies

.PHONY: check
check: backend-check web-check mobile-check ## Run every static check and test suite

# ---------------------------------------------------------------------------
# Backend (Spring Boot / Gradle)
# ---------------------------------------------------------------------------

.PHONY: backend-build
backend-build: ## Build the backend jar
	cd $(BACKEND) && ./gradlew build

.PHONY: backend-check
backend-check: ## Run backend tests and quality gates
	cd $(BACKEND) && ./gradlew check

.PHONY: backend-test
backend-test: ## Run backend tests (includes Testcontainers PostGIS)
	cd $(BACKEND) && ./gradlew test

.PHONY: backend-run
backend-run: ## Run the backend locally (needs PostGIS/Redis or docker compose)
	cd $(BACKEND) && ./gradlew bootRun

.PHONY: backend-format
backend-format: ## Apply Spotless formatting to the backend
	cd $(BACKEND) && ./gradlew spotlessApply

# ---------------------------------------------------------------------------
# Web (React / Vite)
# ---------------------------------------------------------------------------

.PHONY: web-install
web-install: ## Install web dependencies
	cd $(WEB) && npm install

.PHONY: web-dev
web-dev: ## Start the Vite dev server on http://localhost:5173
	cd $(WEB) && npm run dev

.PHONY: web-build
web-build: ## Type-check and build the web bundle
	cd $(WEB) && npm run build

.PHONY: web-test
web-test: ## Run the web tests
	cd $(WEB) && npm test

.PHONY: web-lint
web-lint: ## Lint the web sources
	cd $(WEB) && npm run lint

.PHONY: web-check
web-check: web-lint web-build web-test ## Run every web check

# ---------------------------------------------------------------------------
# Mobile (Flutter)
# ---------------------------------------------------------------------------

.PHONY: mobile-install
mobile-install: ## Fetch Flutter dependencies
	cd $(MOBILE) && flutter pub get

.PHONY: mobile-test
mobile-test: ## Run the Flutter tests
	cd $(MOBILE) && flutter test

.PHONY: mobile-check
mobile-check: ## Analyze and test the Flutter application
	cd $(MOBILE) && flutter analyze && flutter test

.PHONY: mobile-run
mobile-run: ## Run the Flutter app against the local backend
	cd $(MOBILE) && flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8080

# ---------------------------------------------------------------------------
# Infrastructure (Docker Compose)
# ---------------------------------------------------------------------------

.PHONY: up
up: ## Start PostgreSQL/PostGIS, Redis, MinIO and the backend
	$(COMPOSE) up -d --build

.PHONY: up-infra
up-infra: ## Start only the infrastructure services
	$(COMPOSE) up -d postgres redis minio

.PHONY: down
down: ## Stop every container (keeps volumes)
	$(COMPOSE) down

.PHONY: down-volumes
down-volumes: ## Stop every container and delete the data volumes
	$(COMPOSE) down -v

.PHONY: logs
logs: ## Follow the container logs
	$(COMPOSE) logs -f --tail=100

.PHONY: ps
ps: ## List the running containers
	$(COMPOSE) ps

.PHONY: health
health: ## Call GET /api/v1/health on the running backend
	curl -fsS http://localhost:$${SERVER_PORT:-8080}/api/v1/health | python3 -m json.tool || \
		curl -i http://localhost:$${SERVER_PORT:-8080}/api/v1/health

.PHONY: clean
clean: ## Remove build outputs and dependencies
	cd $(BACKEND) && ./gradlew clean
	rm -rf $(WEB)/dist $(WEB)/node_modules $(MOBILE)/.dart_tool
