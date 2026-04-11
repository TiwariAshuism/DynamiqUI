# Regenerate OpenAPI 2.0 / Swagger UI assets (cmd/sdui-bff/docs).
.PHONY: swagger
swagger:
	cd cmd/sdui-bff && go run github.com/swaggo/swag/cmd/swag@v1.16.3 init -g main.go -o docs -d .,../../internal/handlers,../../internal/models --parseDependency --parseInternal
