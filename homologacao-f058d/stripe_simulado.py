"""Fixtures HTTP do SDK Java e entrega assinada para o gate local 08D."""

from contextlib import contextmanager
from http.server import BaseHTTPRequestHandler, HTTPServer
import hmac
import json
import time
from threading import Thread
from urllib.parse import parse_qs, urlsplit
from urllib.request import ProxyHandler, Request, build_opener


CHAVE = "sk_test_Sintetica"
SEGREDO = "whsec_Sintetico"
PRECO = {
    "id": "price_Sintetico", "object": "price", "livemode": False, "active": True,
    "currency": "brl", "unit_amount": 990, "billing_scheme": "per_unit",
    "recurring": {"interval": "month", "interval_count": 1, "usage_type": "licensed"},
}
VERSAO = "2026-11-18.endive"


def listar(dados):
    return {"object": "list", "has_more": False, "data": list(dados)}


def objeto(tipo, identificador, **campos):
    return dict(id=identificador, object=tipo, livemode=False, **campos)


class StripeSimulado:
    def __init__(self, api, retorno):
        self.api = api
        self.retorno = retorno
        self.registros = {"customers": {}, "checkout/sessions": {}, "subscriptions": {},
                          "invoices": {}, "charges": {}}
        self.idempotencia = {}

    def criar(self, caminho, campos):
        def campo(nome):
            return campos[nome][0]

        metadados = {"bwserp_tenant": campo("metadata[bwserp_tenant]")}
        if caminho == "customers":
            return objeto("customer", f"cus_sim{len(self.registros[caminho]) + 1}",
                          metadata=metadados)
        assert caminho == "checkout/sessions"
        assert campo("mode") == "subscription" and campo("ui_mode") == "elements"
        assert campo("return_url") == self.retorno
        assert campo("allowed_payment_method_types[0]") == "card"
        assert campo("line_items[0][price]") == PRECO["id"]
        assert campo("line_items[0][quantity]") == "1"
        assert campo("expand[0]") == "line_items"
        cliente = campo("customer")
        assert self.registros["customers"][cliente]["metadata"] == metadados
        metadados["bwserp_attempt"] = campo("metadata[bwserp_attempt]")
        assert campo("client_reference_id") == metadados["bwserp_attempt"]
        for nome, valor in metadados.items():
            assert campo(f"subscription_data[metadata][{nome}]") == valor
        numero = len(self.registros[caminho]) + 1
        sessao_id = f"cs_test_sim{numero}"
        linha = {"id": f"li_sim{numero}", "object": "item", "quantity": 1,
                 "currency": "brl", "amount_total": 990, "price": PRECO}
        return objeto(
            "checkout.session", sessao_id, mode="subscription", ui_mode="elements",
            status="open", currency="brl", customer=cliente, metadata=metadados,
            client_reference_id=metadados["bwserp_attempt"], expires_at=int(campo("expires_at")),
            client_secret=f"{sessao_id}_secret_sintetico", url=None, payment_status="unpaid",
            subscription=None, invoice=None, customer_details=None, customer_email=None,
            amount_total=990, allowed_payment_method_types=["card"], payment_method_types=["card"],
            return_url=self.retorno,
            line_items=listar([linha]) | {"url": f"/v1/checkout/sessions/{sessao_id}/line_items"},
        )

    def responder(self, metodo, alvo, cabecalhos, corpo):
        url = urlsplit(alvo)
        if metodo == "POST" and url.path == "/confirmar":
            self.confirmar(json.loads(corpo)["clientSecret"])
            return {}
        if metodo == "GET" and url.path == "/contagens":
            return {nome: len(dados) for nome, dados in self.registros.items()}
        assert cabecalhos["Authorization"] == "Bearer " + CHAVE
        assert cabecalhos["Stripe-Version"] == VERSAO
        rota = url.path.removeprefix("/v1/")
        if metodo == "POST":
            chave = cabecalhos["Idempotency-Key"]
            assert chave
            identidade = (rota, chave)
            if identidade not in self.idempotencia:
                dados = self.criar(rota, parse_qs(corpo.decode()))
                self.registros[rota][dados["id"]] = dados
                self.idempotencia[identidade] = (corpo, dados)
            original, dados = self.idempotencia[identidade]
            assert original == corpo
            return dados
        if rota == "prices/" + PRECO["id"]:
            return PRECO
        if rota == "customers/search":
            consulta = parse_qs(url.query)["query"][0]
            return {"object": "search_result", "has_more": False, "data": [
                registro for registro in self.registros["customers"].values()
                if consulta == f"metadata['bwserp_tenant']:'{registro['metadata']['bwserp_tenant']}'"
            ]}
        if rota in ("invoices", "checkout/sessions"):
            campo = "subscription" if rota == "invoices" else "customer"
            valor = parse_qs(url.query)[campo][0]
            return listar(r for r in self.registros[rota].values() if r.get(campo) == valor)
        colecao, identificador = rota.rsplit("/", 1)
        return self.registros[colecao][identificador]

    def confirmar(self, segredo):
        sessao, = (s for s in self.registros["checkout/sessions"].values()
                   if s["client_secret"] == segredo and s["status"] == "open")
        numero = sessao["id"].removeprefix("cs_test_sim")
        assinatura, fatura, intent, charge = (prefixo + numero for prefixo in ("sub_", "in_", "pi_", "ch_"))
        cliente = sessao["customer"]
        inicio = int(time.time()) - 1
        fim = inicio + 30 * 86400
        sessao.update(status="complete", payment_status="paid", subscription=assinatura, invoice=fatura)
        self.registros["subscriptions"][assinatura] = objeto(
            "subscription", assinatura, customer=cliente, status="active",
            collection_method="charge_automatically", metadata=sessao["metadata"],
            latest_invoice=fatura, items=listar([{"price": PRECO, "quantity": 1}]),
        )
        pagamento = objeto(
            "invoice_payment", "inpay_" + numero, invoice=fatura, currency="brl",
            status="paid", amount_paid=990, payment={"type": "payment_intent", "payment_intent": objeto(
                "payment_intent", intent, customer=cliente, currency="brl", status="succeeded",
                amount_received=990, latest_charge=charge,
            )},
        )
        self.registros["invoices"][fatura] = objeto(
            "invoice", fatura, customer=cliente, subscription=assinatura, currency="brl",
            status="paid", billing_reason="subscription_create", amount_paid=990,
            parent={"subscription_details": {"subscription": assinatura}},
            lines=listar([{"currency": "brl", "quantity": 1, "amount": 990,
                           "parent": {"subscription_item_details": {"subscription": assinatura, "proration": False}},
                           "pricing": {"price_details": {"price": PRECO["id"]}},
                           "period": {"start": inicio, "end": fim}}]),
            payments=listar([pagamento]),
        )
        self.registros["charges"][charge] = objeto(
            "charge", charge, payment_intent=intent, currency="brl", status="succeeded",
            paid=True, captured=True, amount_captured=990,
            payment_method_details={"type": "card", "card": {"funding": "credit"}},
        )
        self.entregar("invoice.paid", fatura, valido=False)
        self.entregar("invoice.paid", fatura)
        self.entregar("invoice.paid", fatura)
        self.entregar("checkout.session.completed", sessao["id"])

    def entregar(self, tipo, identificador, valido=True):
        corpo = json.dumps(objeto("event", "evt_" + identificador, api_version=VERSAO,
                                  type=tipo, data={"object": {"id": identificador}})).encode()
        instante = str(int(time.time()))
        assinatura = hmac.digest(SEGREDO.encode(), instante.encode() + b"." + corpo, "sha256").hex()
        if not valido:
            assinatura = "0" * 64
        requisicao = Request(self.api + "/api/v1/webhooks/stripe", data=corpo, headers={
            "Content-Type": "application/json", "Stripe-Signature": f"t={instante},v1={assinatura}",
        })
        cliente = build_opener(ProxyHandler({}))
        try:
            with cliente.open(requisicao, timeout=5) as resposta:
                assert valido and resposta.status == 204
        except OSError as erro:
            if valido or getattr(erro, "code", None) != 400:
                raise


@contextmanager
def servir_stripe(api, retorno):
    fixture = StripeSimulado(api, retorno)

    class Handler(BaseHTTPRequestHandler):
        def atender(self):
            corpo = self.rfile.read(int(self.headers.get("Content-Length", "0")))
            try:
                resposta = fixture.responder(self.command, self.path, self.headers, corpo)
                status = 200
            except (AssertionError, OSError, KeyError, ValueError):
                status, resposta = 400, {"error": {"message": "Contrato sintético divergente"}}
            dados = json.dumps(resposta).encode()
            self.send_response(status)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(dados)))
            self.end_headers()
            self.wfile.write(dados)

        do_GET = atender
        do_POST = atender

        def log_message(self, *_args):
            pass

    with HTTPServer(("127.0.0.1", 0), Handler) as servidor:
        thread = Thread(target=servidor.serve_forever)
        thread.start()
        try:
            yield f"http://127.0.0.1:{servidor.server_port}"
        finally:
            servidor.shutdown()
            thread.join()
