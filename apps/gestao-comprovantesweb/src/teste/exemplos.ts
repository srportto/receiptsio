import type { components } from '../api/gerado/query.ts';

// Dados de teste da query. Os registros marcados "contrato" são cópias dos `examples` de
// docs/contratos-rest/gestao-comprovantesquery/openapi.yaml (versão 1.1.0). Os marcados "fixture" não
// estão no contrato: são apoio dos cenários da change (COMPTED v1 com 5 indexadores, COMPPIX v4 ativo etc.).

type Q = components['schemas'];

export const modelosResumo: Q['ModeloResumo'][] = [
  // contrato: ?situacao=ATIVO&size=2
  { idModelo: 'COMPBOL', versao: 1, descricao: 'Comprovante de boleto', situacao: 'ATIVO', dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' },
  // contrato
  { idModelo: 'COMPPIX', versao: 2, descricao: 'Comprovante de PIX', situacao: 'ATIVO', dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' },
  // fixture: rascunho da próxima versão do PIX
  { idModelo: 'COMPPIX', versao: 3, descricao: 'Comprovante de PIX (rascunho v3)', situacao: 'RASCUNHO', dataHoraAtualizacao: '2026-11-23T09:00:00-03:00' },
  // fixture: clone publicado do v2 (cenário "publicar")
  { idModelo: 'COMPPIX', versao: 4, descricao: 'Comprovante de PIX (v4)', situacao: 'ATIVO', dataHoraAtualizacao: '2026-11-24T09:00:00-03:00' },
  // fixture: modelo publicado com cinco indexadores
  { idModelo: 'COMPTED', versao: 1, descricao: 'Comprovante de TED', situacao: 'ATIVO', dataHoraAtualizacao: '2026-11-20T12:00:00-03:00' },
  // contrato (rascunho sem indexador 1)
  { idModelo: 'COMPBOL', versao: 2, descricao: 'Comprovante de boleto (rascunho)', situacao: 'RASCUNHO', dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' },
  // contrato (rascunho criado só com a descrição)
  { idModelo: 'COMPDOC', versao: 1, descricao: 'Comprovante de DOC (em montagem)', situacao: 'RASCUNHO', dataHoraAtualizacao: '2026-11-28T10:00:00-03:00' },
  // fixture: versão retirada
  { idModelo: 'COMPOLD', versao: 1, descricao: 'Modelo retirado', situacao: 'INATIVO', dataHoraAtualizacao: '2026-10-01T08:00:00-03:00' },
];

const indexadoresTed: Q['CampoEstrutural'][] = [1, 2, 3, 4, 5].map((posicao) => ({
  idCampo: 100 + posicao,
  nomeCampo: `indexador_ted_${posicao}`,
  tipoDado: 'TEXTO',
  ordem: posicao,
  aceitaNuloVazio: false,
  posicaoIndexador: posicao,
  descricaoCampoTemplate: null,
  descricaoBase: `Indexador ${posicao} do TED`,
  descricaoEfetiva: `Indexador ${posicao} do TED`,
}));

// Chave: `${idModelo}/${versao}`.
export const detalhesModelo: Record<string, Q['ModeloDetalhe']> = {
  // contrato: compbol-v2 (rascunho sem indexador 1)
  'COMPBOL/2': {
    idModelo: 'COMPBOL',
    versao: 2,
    descricao: 'Comprovante de boleto (rascunho)',
    situacao: 'RASCUNHO',
    dataHoraCriacao: '2026-11-22T15:00:00-03:00',
    dataHoraAtualizacao: '2026-11-22T15:00:00-03:00',
    templateEstrutural: {
      idTemplate: '0190a1b2-0000-7000-8000-000000000001',
      nome: 'Estrutura BOLETO v2',
      situacao: 'RASCUNHO',
      campos: [
        {
          idCampo: 12,
          nomeCampo: 'linha_digitavel',
          tipoDado: 'TEXTO',
          ordem: 1,
          aceitaNuloVazio: false,
          posicaoIndexador: 2,
          descricaoCampoTemplate: null,
          descricaoBase: 'Linha digitável do boleto',
          descricaoEfetiva: 'Linha digitável do boleto',
        },
      ],
    },
    templateVariavel: {
      idTemplate: '0190a1b2-0000-7000-8000-000000000002',
      nome: 'Variável BOLETO v2',
      situacao: 'RASCUNHO',
      campos: [],
    },
  },
  // contrato: rascunho-sem-templates
  'COMPDOC/1': {
    idModelo: 'COMPDOC',
    versao: 1,
    descricao: 'Comprovante de DOC (em montagem)',
    situacao: 'RASCUNHO',
    dataHoraCriacao: '2026-11-28T10:00:00-03:00',
    dataHoraAtualizacao: '2026-11-28T10:00:00-03:00',
    templateEstrutural: null,
    templateVariavel: null,
  },
  // fixture (tarefa 4.2): rascunho com template estrutural em rascunho (sem campos) e variável publicado
  'COMPPIX/3': {
    idModelo: 'COMPPIX',
    versao: 3,
    descricao: 'Comprovante de PIX (rascunho v3)',
    situacao: 'RASCUNHO',
    dataHoraCriacao: '2026-11-23T09:00:00-03:00',
    dataHoraAtualizacao: '2026-11-23T09:00:00-03:00',
    templateEstrutural: {
      idTemplate: '0190a1b2-0000-7000-8000-000000000012',
      nome: 'Estrutura PIX v3 (rascunho)',
      situacao: 'RASCUNHO',
      campos: [],
    },
    templateVariavel: {
      idTemplate: '0190a1b2-0000-7000-8000-000000000021',
      nome: 'Variáveis PIX v1',
      situacao: 'PUBLICADO',
      campos: [],
    },
  },
  // fixture: publicado, cinco indexadores em ordem, template variável com origem da descrição
  'COMPTED/1': {
    idModelo: 'COMPTED',
    versao: 1,
    descricao: 'Comprovante de TED',
    situacao: 'ATIVO',
    dataHoraCriacao: '2026-11-20T12:00:00-03:00',
    dataHoraAtualizacao: '2026-11-20T12:00:00-03:00',
    templateEstrutural: {
      idTemplate: '0190a1b2-0000-7000-8000-000000000051',
      nome: 'Estrutura TED v1',
      situacao: 'PUBLICADO',
      campos: indexadoresTed,
    },
    templateVariavel: {
      idTemplate: '0190a1b2-0000-7000-8000-000000000052',
      nome: 'Variáveis TED v1',
      situacao: 'PUBLICADO',
      campos: [
        {
          idCampo: 8,
          nomeCampo: 'motivo_pagamento',
          tipoDado: 'TEXTO',
          ordem: 1,
          aceitaNuloVazio: true,
          descricaoCampoTemplate: 'Motivo informado pelo pagador',
          descricaoBase: 'Motivo ou descrição do pagamento',
          descricaoEfetiva: 'Motivo informado pelo pagador',
        },
        {
          idCampo: 9,
          nomeCampo: 'finalidade',
          tipoDado: 'TEXTO',
          ordem: 2,
          aceitaNuloVazio: true,
          descricaoCampoTemplate: null,
          descricaoBase: null,
          descricaoEfetiva: null,
        },
      ],
    },
  },
};

export const camposResumo: Q['CampoResumo'][] = [
  // contrato
  { idCampo: 13, nomeCampo: 'chave_pix_recebedor', tipoDado: 'TEXTO', descricaoBase: 'Chave PIX do recebedor', dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' },
  // fixture (campo do template estrutural)
  { idCampo: 1, nomeCampo: 'id_transacao', tipoDado: 'UUID', descricaoBase: 'Identificador único da transação', dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' },
  // contrato (template variável órfão)
  { idCampo: 8, nomeCampo: 'motivo_pagamento', tipoDado: 'TEXTO', descricaoBase: 'Motivo ou descrição do pagamento', dataHoraAtualizacao: '2026-11-28T10:00:00-03:00' },
  // contrato
  { idCampo: 12, nomeCampo: 'linha_digitavel', tipoDado: 'TEXTO', descricaoBase: 'Linha digitável do boleto', dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' },
  // fixture
  { idCampo: 20, nomeCampo: 'valor', tipoDado: 'DECIMAL', descricaoBase: null, dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' },
];

export const templatesEstruturais: Q['TemplateResumo'][] = [
  // contrato
  { idTemplate: '0190a1b2-0000-7000-8000-000000000011', nome: 'Estrutura Boleto v2 (rascunho)', descricao: 'Rascunho sem indexador 1: ainda não pode ser publicado', situacao: 'RASCUNHO', quantidadeCampos: 4, quantidadeModelosQueUsam: 1, possuiIndexador1: false, dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' },
  // contrato
  { idTemplate: '0190a1b2-0000-7000-8000-000000000012', nome: 'Estrutura PIX v3 (rascunho)', descricao: 'Rascunho da próxima versão do PIX', situacao: 'RASCUNHO', quantidadeCampos: 4, quantidadeModelosQueUsam: 1, possuiIndexador1: true, dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' },
  // contrato (publicado, usado por COMPPIX v2)
  { idTemplate: '0190a1b2-0000-7000-8000-000000000031', nome: 'Estrutura PIX v2', descricao: 'Campos obrigatórios do comprovante PIX (versão vigente)', situacao: 'PUBLICADO', quantidadeCampos: 2, quantidadeModelosQueUsam: 1, possuiIndexador1: true, dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' },
  // fixture (publicado, usado por COMPTED v1)
  { idTemplate: '0190a1b2-0000-7000-8000-000000000051', nome: 'Estrutura TED v1', descricao: null, situacao: 'PUBLICADO', quantidadeCampos: 5, quantidadeModelosQueUsam: 1, possuiIndexador1: true, dataHoraAtualizacao: '2026-11-20T12:00:00-03:00' },
];

export const templatesVariaveis: Q['TemplateResumo'][] = [
  // contrato
  { idTemplate: '0190a1b2-0000-7000-8000-000000000021', nome: 'Variáveis PIX v1', descricao: 'Campos opcionais do comprovante PIX (primeira versão)', situacao: 'PUBLICADO', quantidadeCampos: 3, quantidadeModelosQueUsam: 1, possuiIndexador1: null, dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' },
  // contrato
  { idTemplate: '0190a1b2-0000-7000-8000-000000000022', nome: 'Variáveis PIX v2', descricao: 'Campos opcionais do comprovante PIX (versão vigente)', situacao: 'PUBLICADO', quantidadeCampos: 5, quantidadeModelosQueUsam: 1, possuiIndexador1: null, dataHoraAtualizacao: '2026-11-22T15:00:00-03:00' },
  // contrato (órfão)
  { idTemplate: '0190a1b2-0000-7000-8000-000000000041', nome: 'Variáveis DOC v1', descricao: null, situacao: 'RASCUNHO', quantidadeCampos: 1, quantidadeModelosQueUsam: 0, possuiIndexador1: null, dataHoraAtualizacao: '2026-11-28T10:00:00-03:00' },
  // fixture (publicado, usado por COMPTED v1)
  { idTemplate: '0190a1b2-0000-7000-8000-000000000052', nome: 'Variáveis TED v1', descricao: null, situacao: 'PUBLICADO', quantidadeCampos: 2, quantidadeModelosQueUsam: 1, possuiIndexador1: null, dataHoraAtualizacao: '2026-11-20T12:00:00-03:00' },
];

// Detalhes de template estrutural e variável, por `tipo/idTemplate`.
export const detalhesTemplateEstrutural: Record<string, Q['TemplateEstruturalDetalhe']> = {
  // contrato: comppix-v2 (campos resumidos)
  '0190a1b2-0000-7000-8000-000000000031': {
    idTemplate: '0190a1b2-0000-7000-8000-000000000031',
    nome: 'Estrutura PIX v2',
    descricao: 'Campos obrigatórios do comprovante PIX (versão vigente)',
    situacao: 'PUBLICADO',
    dataHoraCriacao: '2026-11-22T15:00:00-03:00',
    dataHoraAtualizacao: '2026-11-22T15:00:00-03:00',
    campos: [
      { idCampo: 1, nomeCampo: 'id_transacao', tipoDado: 'UUID', ordem: 1, aceitaNuloVazio: false, posicaoIndexador: 1, descricaoCampoTemplate: null, descricaoBase: 'Identificador único da transação', descricaoEfetiva: 'Identificador único da transação' },
      { idCampo: 13, nomeCampo: 'chave_pix_recebedor', tipoDado: 'TEXTO', ordem: 2, aceitaNuloVazio: false, posicaoIndexador: 2, descricaoCampoTemplate: null, descricaoBase: 'Chave PIX do recebedor', descricaoEfetiva: 'Chave PIX do recebedor' },
    ],
    modelosQueUsam: [{ idModelo: 'COMPPIX', versao: 2, situacao: 'ATIVO' }],
    modelosQueUsamTruncado: false,
  },
  // fixture (tarefa 4.4): rascunho usado pelo COMPPIX v3, que o seletor avisa antes de reaproveitar
  '0190a1b2-0000-7000-8000-000000000012': {
    idTemplate: '0190a1b2-0000-7000-8000-000000000012',
    nome: 'Estrutura PIX v3 (rascunho)',
    descricao: 'Rascunho da próxima versão do PIX',
    situacao: 'RASCUNHO',
    dataHoraCriacao: '2026-11-22T15:00:00-03:00',
    dataHoraAtualizacao: '2026-11-22T15:00:00-03:00',
    campos: [
      { idCampo: 1, nomeCampo: 'id_transacao', tipoDado: 'UUID', ordem: 1, aceitaNuloVazio: false, posicaoIndexador: 1, descricaoCampoTemplate: null, descricaoBase: 'Identificador único da transação', descricaoEfetiva: 'Identificador único da transação' },
      { idCampo: 13, nomeCampo: 'chave_pix_recebedor', tipoDado: 'TEXTO', ordem: 2, aceitaNuloVazio: false, posicaoIndexador: 2, descricaoCampoTemplate: null, descricaoBase: 'Chave PIX do recebedor', descricaoEfetiva: 'Chave PIX do recebedor' },
    ],
    modelosQueUsam: [{ idModelo: 'COMPPIX', versao: 3, situacao: 'RASCUNHO' }],
    modelosQueUsamTruncado: false,
  },
  // fixture: usado por COMPTED v1
  '0190a1b2-0000-7000-8000-000000000051': {
    idTemplate: '0190a1b2-0000-7000-8000-000000000051',
    nome: 'Estrutura TED v1',
    descricao: null,
    situacao: 'PUBLICADO',
    dataHoraCriacao: '2026-11-20T12:00:00-03:00',
    dataHoraAtualizacao: '2026-11-20T12:00:00-03:00',
    campos: indexadoresTed,
    modelosQueUsam: [{ idModelo: 'COMPTED', versao: 1, situacao: 'ATIVO' }],
    modelosQueUsamTruncado: false,
  },
};

export const detalhesTemplateVariavel: Record<string, Q['TemplateVariavelDetalhe']> = {
  // contrato: orfao (rascunho que nenhum modelo usa)
  '0190a1b2-0000-7000-8000-000000000041': {
    idTemplate: '0190a1b2-0000-7000-8000-000000000041',
    nome: 'Variáveis DOC v1',
    descricao: null,
    situacao: 'RASCUNHO',
    dataHoraCriacao: '2026-11-28T10:00:00-03:00',
    dataHoraAtualizacao: '2026-11-28T10:00:00-03:00',
    campos: [
      { idCampo: 8, nomeCampo: 'motivo_pagamento', tipoDado: 'TEXTO', ordem: 1, aceitaNuloVazio: true, descricaoCampoTemplate: null, descricaoBase: 'Motivo ou descrição do pagamento', descricaoEfetiva: 'Motivo ou descrição do pagamento' },
    ],
    modelosQueUsam: [],
    modelosQueUsamTruncado: false,
  },
};
