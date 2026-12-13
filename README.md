# Bebidas à porta

Duas apps Android feitas a partir do mesmo código:

- **Bebidas à porta** (`cliente`): catálogo, carrinho, custo de entrega e envio da encomenda.
- **Loja Encomendas** (`loja`): lista de encomendas, mudança de estado e avisos de encomendas novas.

As encomendas, os produtos, as zonas e a configuração ficam numa folha Google, servida pelo Apps Script em `servidor/Codigo.gs`.

## Como compilar
Cada envio para `main` compila as duas APK no GitHub Actions. Ficam em **Releases**.

## Ligar ao servidor
Põe o URL da Aplicação Web (termina em `/exec`) em `gradle.properties`, na linha `URL_ENCOMENDAS=`.
