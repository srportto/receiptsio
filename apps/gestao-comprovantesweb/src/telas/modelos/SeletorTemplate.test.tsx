import { useState, type FormEvent } from 'react';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { QueryClient } from '@tanstack/react-query';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { components } from '../../api/gerado/query.ts';
import { Providers } from '../../providers.tsx';
import { servidor } from '../../teste/setup.ts';
import { consultasPadrao, problema } from '../../teste/consultas.ts';
import { detalhesTemplateEstrutural, templatesEstruturais, templatesVariaveis } from '../../teste/exemplos.ts';
import { SeletorTemplate, type EscolhaTemplate } from './SeletorTemplate.tsx';
import { chaves } from '../../api/chaves.ts';

// Tarefa 4.4: seletor controlado de template. Um teste por cenário do requisito "Seletor de template"
// (sete), mais os cenários extras da tarefa: modelo atual, paginação, voltar à opção padrão, detalhe com erro,
// prévia, erro externo e tipo dos botões.

const QUERY = '*/api/query';
const COMMAND = '*/api/command';
const ID_NOVO = '019ab5c0-0000-7000-8000-000000000099';
const ID_PIX_V2_VARIAVEL = '0190a1b2-0000-7000-8000-000000000022';
const ID_PIX_V2_ESTRUTURAL = '0190a1b2-0000-7000-8000-000000000031';
const ID_PIX_V3_RASCUNHO = '0190a1b2-0000-7000-8000-000000000012';

type Resumo = components['schemas']['TemplateResumo'];

// Mesma regra de paginação e de filtro da query (page a partir de 1, size padrão 20).
function responderListagem(itens: Resumo[], url: URL) {
  const situacao = url.searchParams.get('situacao');
  const nome = url.searchParams.get('nome')?.toLowerCase();
  const pagina = Number(url.searchParams.get('page') ?? 1);
  const tamanho = Number(url.searchParams.get('size') ?? 20);
  const filtrados = itens.filter(
    (item) => (!situacao || item.situacao === situacao) && (!nome || item.nome.toLowerCase().includes(nome)),
  );
  const inicio = (pagina - 1) * tamanho;
  return HttpResponse.json({
    items: filtrados.slice(inicio, inicio + tamanho),
    pagination: { page: pagina, size: tamanho, totalElements: filtrados.length, totalPages: Math.ceil(filtrados.length / tamanho) },
  });
}

// Instala a listagem de um tipo e devolve as URLs recebidas (para contar requisições).
function registrarListagem(tipo: 'estruturais' | 'variaveis', itens: Resumo[]) {
  const urls: URL[] = [];
  servidor.use(
    http.get(`${QUERY}/templates-${tipo}`, ({ request }) => {
      const url = new URL(request.url);
      urls.push(url);
      return responderListagem(itens, url);
    }),
  );
  return urls;
}

// Conta as requisições de criação de template (POST) e guarda os corpos recebidos.
function registrarCriacao(tipo: 'estruturais' | 'variaveis') {
  const corpos: Record<string, unknown>[] = [];
  servidor.use(
    http.post(`${COMMAND}/templates-${tipo}`, async ({ request }) => {
      corpos.push((await request.json()) as Record<string, unknown>);
      return HttpResponse.json(
        { idTemplate: ID_NOVO, nome: 'Novo', descricao: null, situacao: 'RASCUNHO', campos: [] },
        { status: 201, headers: { ETag: '"1"', Location: `/templates-${tipo}/${ID_NOVO}` } },
      );
    }),
  );
  return corpos;
}

// Pausa curta, maior que a janela de 300 ms da busca.
function pausa(ms: number) {
  return new Promise((resolver) => setTimeout(resolver, ms));
}

interface Opcoes {
  tipo?: 'estrutural' | 'variavel';
  valor?: EscolhaTemplate;
  opcaoPadrao?: 'copiarDaOrigem' | 'depois';
  nomeOrigem?: string;
  modeloAtual?: { idModelo: string; versao: number };
  erro?: string;
  aoEscolher?: (escolha: EscolhaTemplate) => void;
}

// Monta o seletor com o valor controlado por um pai de teste, como a tela faz.
interface PropriedadesControlado extends Omit<Opcoes, 'tipo' | 'valor' | 'aoEscolher'> {
  tipo: 'estrutural' | 'variavel';
  inicial: EscolhaTemplate;
  aoEscolher: (escolha: EscolhaTemplate) => void;
}

function Controlado({ tipo, inicial, aoEscolher, opcaoPadrao, nomeOrigem, modeloAtual, erro }: PropriedadesControlado) {
  const [valor, definirValor] = useState<EscolhaTemplate>(inicial);
  return (
    <SeletorTemplate
      tipo={tipo}
      rotulo={tipo === 'estrutural' ? 'Template estrutural' : 'Template variável'}
      valor={valor}
      opcaoPadrao={opcaoPadrao}
      nomeOrigem={nomeOrigem}
      modeloAtual={modeloAtual}
      erro={erro}
      aoEscolher={(escolha) => {
        definirValor(escolha);
        aoEscolher(escolha);
      }}
    />
  );
}

function renderizar(opcoes: Opcoes = {}) {
  const aoEscolher = opcoes.aoEscolher ?? vi.fn<(escolha: EscolhaTemplate) => void>();
  // Sem repetição automática: o teste controla quando o 503 acontece e quando a pessoa repete.
  const cliente = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <Providers cliente={cliente}>
      <Controlado
        tipo={opcoes.tipo ?? 'estrutural'}
        inicial={opcoes.valor ?? { modo: 'depois' }}
        opcaoPadrao={opcoes.opcaoPadrao}
        nomeOrigem={opcoes.nomeOrigem}
        modeloAtual={opcoes.modeloAtual}
        erro={opcoes.erro}
        aoEscolher={aoEscolher}
      />
    </Providers>,
  );
  return { aoEscolher, cliente };
}

beforeEach(() => {
  servidor.use(...consultasPadrao());
});

describe('SeletorTemplate: cenários do requisito "Seletor de template"', () => {
  it('buscar e usar um publicado: fica escolhido, com aviso de somente leitura, sem criar nada', async () => {
    const usuario = userEvent.setup();
    registrarListagem('estruturais', templatesEstruturais);
    const criacoes = registrarCriacao('estruturais');
    const { aoEscolher } = renderizar();

    await usuario.type(await screen.findByRole('textbox', { name: 'Buscar por nome' }), 'pix');
    await usuario.click(await screen.findByRole('button', { name: 'Usar Estrutura PIX v2' }));

    expect(aoEscolher).toHaveBeenCalledWith({
      modo: 'usar',
      idTemplate: ID_PIX_V2_ESTRUTURAL,
      nome: 'Estrutura PIX v2',
      situacao: 'PUBLICADO',
    });
    expect(await screen.findByText(/somente leitura/i)).toBeInTheDocument();
    expect(criacoes).toEqual([]);
  });

  it('copiar um template: o modal vem com o nome sugerido e cria a cópia com idTemplateOrigem', async () => {
    const usuario = userEvent.setup();
    registrarListagem('variaveis', templatesVariaveis);
    const criacoes = registrarCriacao('variaveis');
    const { aoEscolher } = renderizar({ tipo: 'variavel' });

    await usuario.click(await screen.findByRole('button', { name: 'Copiar Variáveis PIX v2' }));
    const modal = await screen.findByRole('dialog');
    const nome = within(modal).getByRole('textbox', { name: 'Nome do template' });
    expect(nome).toHaveValue('Variáveis PIX v2 (cópia)');
    await usuario.clear(nome);
    await usuario.type(nome, 'Variáveis DOC v1');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar cópia' }));

    await waitFor(() =>
      expect(aoEscolher).toHaveBeenCalledWith({
        modo: 'usar',
        idTemplate: ID_NOVO,
        nome: 'Novo',
        situacao: 'RASCUNHO',
        criado: true,
      }),
    );
    expect(criacoes).toEqual([
      expect.objectContaining({ nome: 'Variáveis DOC v1', idTemplateOrigem: ID_PIX_V2_VARIAVEL }),
    ]);
  });

  it('criar template vazio: o modal não envia origem e o template criado fica escolhido', async () => {
    const usuario = userEvent.setup();
    registrarListagem('estruturais', templatesEstruturais);
    const criacoes = registrarCriacao('estruturais');
    const { aoEscolher } = renderizar();

    await usuario.click(await screen.findByRole('button', { name: 'Criar novo' }));
    const modal = await screen.findByRole('dialog');
    await usuario.type(within(modal).getByRole('textbox', { name: 'Nome do template' }), 'Estrutura TED v2');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar template' }));

    await waitFor(() =>
      expect(aoEscolher).toHaveBeenCalledWith({
        modo: 'usar',
        idTemplate: ID_NOVO,
        nome: 'Novo',
        situacao: 'RASCUNHO',
        criado: true,
      }),
    );
    expect(criacoes).toHaveLength(1);
    expect(criacoes[0]).not.toHaveProperty('idTemplateOrigem');
  });

  // Escritas não esperam a releitura (design D7): com a listagem fora do ar depois do 201, o modal ainda fecha e
  // a escolha do template criado chega ao pai. Antes, o onSuccess esperava a releitura e ficava preso.
  it('criar novo com a releitura da lista sem resposta: o modal fecha e o criado vai para o pai', async () => {
    const usuario = userEvent.setup();
    let criada = false;
    servidor.use(
      http.get(`${QUERY}/templates-estruturais`, ({ request }) => {
        if (criada) return new Promise<never>(() => undefined);
        return responderListagem(templatesEstruturais, new URL(request.url));
      }),
    );
    const criacoes: Record<string, unknown>[] = [];
    servidor.use(
      http.post(`${COMMAND}/templates-estruturais`, async ({ request }) => {
        criacoes.push((await request.json()) as Record<string, unknown>);
        criada = true;
        return HttpResponse.json(
          { idTemplate: ID_NOVO, nome: 'Novo', descricao: null, situacao: 'RASCUNHO', campos: [] },
          { status: 201, headers: { ETag: '"1"', Location: `/templates-estruturais/${ID_NOVO}` } },
        );
      }),
    );
    const { aoEscolher } = renderizar();

    await usuario.click(await screen.findByRole('button', { name: 'Criar novo' }));
    const modal = await screen.findByRole('dialog');
    await usuario.type(within(modal).getByRole('textbox', { name: 'Nome do template' }), 'Estrutura TED v2');
    await usuario.click(within(modal).getByRole('button', { name: 'Criar template' }));

    await waitFor(() =>
      expect(aoEscolher).toHaveBeenCalledWith({
        modo: 'usar',
        idTemplate: ID_NOVO,
        nome: 'Novo',
        situacao: 'RASCUNHO',
        criado: true,
      }),
    );
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(criacoes).toHaveLength(1);
  });

  it('rascunho usado por outro modelo: avisa COMPPIX v3, põe Copiar em destaque e permite usar mesmo assim', async () => {
    const usuario = userEvent.setup();
    registrarListagem('estruturais', templatesEstruturais);
    const { aoEscolher } = renderizar();

    await usuario.click(await screen.findByRole('button', { name: 'Usar Estrutura PIX v3 (rascunho)' }));

    const aviso = await screen.findByRole('alert');
    expect(within(aviso).getByText(/COMPPIX v3/)).toBeInTheDocument();
    expect(within(aviso).getByText(/afeta todos os modelos que o usam/i)).toBeInTheDocument();
    expect(within(aviso).getByText(/publicado.*imutável/i)).toBeInTheDocument();
    expect(within(aviso).getByRole('button', { name: 'Copiar' })).toBeInTheDocument();
    expect(aoEscolher).not.toHaveBeenCalled();

    await usuario.click(within(aviso).getByRole('button', { name: 'Usar mesmo assim' }));

    expect(aoEscolher).toHaveBeenCalledWith({
      modo: 'usar',
      idTemplate: ID_PIX_V3_RASCUNHO,
      nome: 'Estrutura PIX v3 (rascunho)',
      situacao: 'RASCUNHO',
    });
  });

  it('releitura do uso que falha com o aviso aberto: o erro aparece e "Usar mesmo assim" continua disponível', async () => {
    const usuario = userEvent.setup();
    registrarListagem('estruturais', templatesEstruturais);
    const { aoEscolher, cliente } = renderizar();

    await usuario.click(await screen.findByRole('button', { name: 'Usar Estrutura PIX v3 (rascunho)' }));
    const aviso = await screen.findByRole('alert');
    expect(within(aviso).getByText(/COMPPIX v3/)).toBeInTheDocument();

    // A releitura do detalhe falha depois de a confirmação já ter os dados: o aviso não pode virar só "Cancelar".
    servidor.use(http.get('*/api/query/templates-estruturais/:idTemplate', () => problema(503, 'Serviço indisponível')));
    await cliente.invalidateQueries({ queryKey: chaves.template('estrutural', ID_PIX_V3_RASCUNHO) });
    await waitFor(() =>
      expect(cliente.getQueryState(chaves.template('estrutural', ID_PIX_V3_RASCUNHO))?.status).toBe('error'),
    );

    expect(await within(aviso).findByText('Serviço indisponível')).toBeInTheDocument();
    expect(within(aviso).getByText(/COMPPIX v3/)).toBeInTheDocument();
    expect(within(aviso).getByRole('button', { name: 'Tentar novamente' })).toBeInTheDocument();
    expect(aoEscolher).not.toHaveBeenCalled();

    await usuario.click(within(aviso).getByRole('button', { name: 'Usar mesmo assim' }));
    expect(aoEscolher).toHaveBeenCalledWith({
      modo: 'usar',
      idTemplate: ID_PIX_V3_RASCUNHO,
      nome: 'Estrutura PIX v3 (rascunho)',
      situacao: 'RASCUNHO',
    });
  });

  it('rascunho usado por outro modelo: Copiar abre a cópia da origem', async () => {
    const usuario = userEvent.setup();
    registrarListagem('estruturais', templatesEstruturais);
    registrarCriacao('estruturais');
    const { aoEscolher } = renderizar();

    await usuario.click(await screen.findByRole('button', { name: 'Usar Estrutura PIX v3 (rascunho)' }));
    const aviso = await screen.findByRole('alert');
    await usuario.click(within(aviso).getByRole('button', { name: 'Copiar' }));

    const modal = await screen.findByRole('dialog');
    expect(within(modal).getByText('Copiar template estrutural')).toBeInTheDocument();
    expect(within(modal).getByRole('textbox', { name: 'Nome do template' })).toHaveValue(
      'Estrutura PIX v3 (rascunho) (cópia)',
    );
    expect(aoEscolher).not.toHaveBeenCalled();
  });

  it('rascunho sem uso: usa direto, sem aviso, e a lista mostra "sem uso"', async () => {
    const usuario = userEvent.setup();
    registrarListagem('variaveis', templatesVariaveis);
    const { aoEscolher } = renderizar({ tipo: 'variavel' });

    const linha = (await screen.findByRole('button', { name: 'Usar Variáveis DOC v1' })).closest('tr');
    expect(linha).not.toBeNull();
    expect(within(linha as HTMLElement).getByText('sem uso')).toBeInTheDocument();

    await usuario.click(screen.getByRole('button', { name: 'Usar Variáveis DOC v1' }));

    expect(aoEscolher).toHaveBeenCalledWith({
      modo: 'usar',
      idTemplate: '0190a1b2-0000-7000-8000-000000000041',
      nome: 'Variáveis DOC v1',
      situacao: 'RASCUNHO',
    });
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('uma consulta por pausa: digitar "boleto" sem pausa gera uma única consulta com o termo completo', async () => {
    const usuario = userEvent.setup();
    const urls = registrarListagem('estruturais', templatesEstruturais);
    renderizar();
    await screen.findByRole('button', { name: 'Usar Estrutura PIX v2' });

    await usuario.type(screen.getByRole('textbox', { name: 'Buscar por nome' }), 'boleto');
    await waitFor(() => expect(urls.some((url) => url.searchParams.has('nome'))).toBe(true));
    await pausa(400);

    const comNome = urls.filter((url) => url.searchParams.has('nome'));
    expect(comNome).toHaveLength(1);
    expect(comNome[0]?.searchParams.get('nome')).toBe('boleto');
  });

  it('query fora do ar: o erro aparece no seletor com nova tentativa, o termo digitado fica e "Criar novo" segue', async () => {
    const usuario = userEvent.setup();
    let falhar = true;
    servidor.use(
      http.get(`${QUERY}/templates-estruturais`, ({ request }) => {
        if (falhar) return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
        return responderListagem(templatesEstruturais, new URL(request.url));
      }),
    );
    const { aoEscolher } = renderizar();

    const busca = screen.getByRole('textbox', { name: 'Buscar por nome' });
    await usuario.type(busca, 'pix');
    expect(await screen.findByText('Serviço indisponível')).toBeInTheDocument();
    expect(busca).toHaveValue('pix');

    await usuario.click(screen.getByRole('button', { name: 'Criar novo' }));
    expect(await screen.findByRole('dialog')).toBeInTheDocument();

    falhar = false;
    await usuario.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    expect(await screen.findByRole('button', { name: 'Usar Estrutura PIX v2' })).toBeInTheDocument();
    expect(aoEscolher).not.toHaveBeenCalled();
  });
});

describe('SeletorTemplate: cenários extras', () => {
  it('modelo atual não conta como outro uso: sem aviso, e Usar escolhe direto', async () => {
    const usuario = userEvent.setup();
    registrarListagem('estruturais', templatesEstruturais);
    const { aoEscolher } = renderizar({ modeloAtual: { idModelo: 'COMPPIX', versao: 3 } });

    await usuario.click(await screen.findByRole('button', { name: 'Usar Estrutura PIX v3 (rascunho)' }));

    expect(await screen.findByText('Nenhum outro modelo usa este rascunho.')).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    await usuario.click(screen.getByRole('button', { name: 'Usar' }));
    expect(aoEscolher).toHaveBeenCalledWith({
      modo: 'usar',
      idTemplate: ID_PIX_V3_RASCUNHO,
      nome: 'Estrutura PIX v3 (rascunho)',
      situacao: 'RASCUNHO',
    });
  });

  it('paginação de 10 em 10, e mudar o filtro de situação volta à página 1', async () => {
    const usuario = userEvent.setup();
    const muitos: Resumo[] = Array.from({ length: 25 }, (_, indice) => ({
      idTemplate: `0190a1b2-0000-7000-8000-${String(indice + 100).padStart(12, '0')}`,
      nome: `Modelo de template ${String(indice + 1).padStart(2, '0')}`,
      descricao: null,
      situacao: indice % 2 === 0 ? 'PUBLICADO' : 'RASCUNHO',
      quantidadeCampos: 1,
      quantidadeModelosQueUsam: 0,
      possuiIndexador1: false,
      dataHoraAtualizacao: '2026-11-22T15:00:00-03:00',
    }));
    const urls = registrarListagem('estruturais', muitos);
    renderizar();

    expect(await screen.findByRole('button', { name: 'Usar Modelo de template 01' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Usar Modelo de template 11' })).not.toBeInTheDocument();

    // O Mantine não põe rótulo nos botões de página: o nome acessível é o número.
    await usuario.click(screen.getByRole('button', { name: '2' }));
    expect(await screen.findByRole('button', { name: 'Usar Modelo de template 11' })).toBeInTheDocument();
    expect(urls.at(-1)?.searchParams.get('page')).toBe('2');
    expect(urls.at(-1)?.searchParams.get('size')).toBe('10');

    await usuario.selectOptions(screen.getByRole('combobox', { name: 'Situação' }), 'PUBLICADO');
    expect(await screen.findByRole('button', { name: 'Usar Modelo de template 01' })).toBeInTheDocument();
    expect(urls.at(-1)?.searchParams.get('page')).toBe('1');
    expect(urls.at(-1)?.searchParams.get('situacao')).toBe('PUBLICADO');
  });

  it('voltar à opção padrão: o botão devolve { modo: copiarDaOrigem }', async () => {
    const usuario = userEvent.setup();
    registrarListagem('variaveis', templatesVariaveis);
    const { aoEscolher } = renderizar({
      tipo: 'variavel',
      valor: { modo: 'usar', idTemplate: ID_PIX_V2_VARIAVEL, nome: 'Variáveis PIX v2', situacao: 'PUBLICADO' },
      opcaoPadrao: 'copiarDaOrigem',
      nomeOrigem: 'Variáveis PIX v1',
    });

    await usuario.click(await screen.findByRole('button', { name: 'Voltar para copiar da origem' }));

    expect(aoEscolher).toHaveBeenCalledWith({ modo: 'copiarDaOrigem' });
  });

  it('detalhe de rascunho com erro: não escolhe em silêncio e repete a leitura do detalhe', async () => {
    const usuario = userEvent.setup();
    registrarListagem('estruturais', templatesEstruturais);
    let falhar = true;
    servidor.use(
      http.get(`${QUERY}/templates-estruturais/:idTemplate`, ({ params }) => {
        if (falhar) return problema(503, 'Serviço indisponível', undefined, { 'Retry-After': '5' });
        return HttpResponse.json({
          idTemplate: String(params.idTemplate),
          nome: 'Estrutura PIX v3 (rascunho)',
          descricao: null,
          situacao: 'RASCUNHO',
          dataHoraCriacao: '2026-11-22T15:00:00-03:00',
          dataHoraAtualizacao: '2026-11-22T15:00:00-03:00',
          campos: [],
          modelosQueUsam: [{ idModelo: 'COMPPIX', versao: 3, situacao: 'RASCUNHO' }],
          modelosQueUsamTruncado: false,
        });
      }),
    );
    const { aoEscolher } = renderizar();

    await usuario.click(await screen.findByRole('button', { name: 'Usar Estrutura PIX v3 (rascunho)' }));
    expect(await screen.findByText('Serviço indisponível')).toBeInTheDocument();
    expect(aoEscolher).not.toHaveBeenCalled();

    falhar = false;
    await usuario.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    expect(await screen.findByText(/COMPPIX v3/)).toBeInTheDocument();
  });

  it('prévia mostra os campos do template e os modelos que o usam', async () => {
    const usuario = userEvent.setup();
    registrarListagem('estruturais', templatesEstruturais);
    renderizar();

    await usuario.click(await screen.findByRole('button', { name: 'Prévia de Estrutura PIX v2' }));

    const tabela = await screen.findByRole('table', { name: 'Campos do template Estrutura PIX v2' });
    expect(within(tabela).getByText('chave_pix_recebedor')).toBeInTheDocument();
    expect(screen.getByText('COMPPIX v2 (ATIVO)')).toBeInTheDocument();
  });

  it('erro externo aparece junto do seletor com role alert', async () => {
    registrarListagem('estruturais', templatesEstruturais);
    renderizar({ erro: 'Não foi possível vincular o template.' });

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível vincular o template.');
  });

  // Regressão (A1): o seletor fica dentro do <form> da tela. Enter no campo de busca não pode enviá-lo.
  it('Enter no campo Buscar por nome não envia o <form> externo da tela', async () => {
    const usuario = userEvent.setup();
    registrarListagem('estruturais', templatesEstruturais);
    const enviadoPeloFormulario = vi.fn((evento: FormEvent<HTMLFormElement>) => evento.preventDefault());
    const cliente = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <Providers cliente={cliente}>
        <form onSubmit={enviadoPeloFormulario}>
          <Controlado tipo="estrutural" inicial={{ modo: 'depois' }} aoEscolher={vi.fn()} />
        </form>
      </Providers>,
    );

    await usuario.type(screen.getByRole('textbox', { name: 'Buscar por nome' }), 'pix{Enter}');
    await pausa(50);

    expect(enviadoPeloFormulario).not.toHaveBeenCalled();
  });

  it('todos os botões do seletor são type="button"', async () => {
    registrarListagem('estruturais', templatesEstruturais);
    renderizar({ opcaoPadrao: 'depois', valor: { modo: 'usar', idTemplate: ID_PIX_V2_ESTRUTURAL, nome: 'Estrutura PIX v2', situacao: 'PUBLICADO' } });
    await screen.findByRole('button', { name: 'Usar Estrutura PIX v2' });

    const botoes = screen.getAllByRole('button');
    expect(botoes.length).toBeGreaterThan(0);
    for (const botao of botoes) {
      expect(botao).toHaveAttribute('type', 'button');
    }
  });
});

// Revisão (prévia): quando a API indica mais modelos além dos listados, a prévia avisa.
describe('SeletorTemplate: prévia com modelos truncados (revisão)', () => {
  it('avisa que há mais modelos além dos listados quando modelosQueUsamTruncado é verdadeiro', async () => {
    const usuario = userEvent.setup();
    registrarListagem('estruturais', templatesEstruturais);
    servidor.use(
      http.get(`${QUERY}/templates-estruturais/:idTemplate`, ({ params }) => {
        const detalhe = detalhesTemplateEstrutural[String(params.idTemplate)];
        if (detalhe === undefined) return undefined;
        return HttpResponse.json({ ...detalhe, modelosQueUsamTruncado: true });
      }),
    );
    renderizar();

    await usuario.click(await screen.findByRole('button', { name: 'Prévia de Estrutura PIX v2' }));

    expect(await screen.findByText(/Há mais modelos além dos listados/)).toBeInTheDocument();
  });
});
