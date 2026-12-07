import { useState, type FormEvent } from 'react';
import { Link as RouterLink, useNavigate, useParams } from 'react-router-dom';
import {
  Alert, Avatar, Box, Button, Card, CardContent, Chip, Divider, Paper, Rating, Stack, TextField, Typography,
} from '@mui/material';
import DownloadRounded from '@mui/icons-material/DownloadRounded';
import EditRounded from '@mui/icons-material/EditRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import ForumRounded from '@mui/icons-material/ForumRounded';
import StarRounded from '@mui/icons-material/StarRounded';
import SchoolRounded from '@mui/icons-material/SchoolRounded';
import { api } from '../../api';
import { PageLoader, useAuth, useFmt } from '../../auth';
import { useConfirm } from '../../confirm';
import { useFlash } from '../../flash';
import { fmtRating, fmtSize, tid } from '../../format';
import { errorMessage, useApi } from '../../useApi';
import type { CommentRow, MaterialDetail } from '../../types';
import ErrorView from '../../components/ErrorView';
import ReportButton from '../../components/ReportButton';
import SelectField from '../../components/SelectField';
import StatusChip from '../../components/StatusChip';

export default function Detail() {
  const { id } = useParams();
  const { data: m, error, reload } = useApi<MaterialDetail>(`/api/materials/${id}`);
  const fmt = useFmt();
  const flash = useFlash();
  const confirm = useConfirm();
  const navigate = useNavigate();
  const [comment, setComment] = useState('');
  if (error) return <ErrorView error={error} />;
  if (!m) return <PageLoader />;

  const run = async (action: () => Promise<{ message: string } | void>, after?: () => void) => {
    try {
      const result = await action();
      if (result?.message) flash.success(result.message);
      await reload();
      after?.();
    } catch (e) {
      flash.error(errorMessage(e));
    }
  };

  const rate = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const score = Number(new FormData(e.currentTarget).get('score'));
    run(() => api(`/api/materials/${id}/rating`, { method: 'PUT', body: { score } }));
  };

  const addComment = (e: FormEvent) => {
    e.preventDefault();
    run(() => api(`/api/materials/${id}/comments`, { body: { body: comment } }), () => setComment(''));
  };

  const remove = async () => {
    if (!(await confirm('Ar tikrai pašalinti šią medžiagą?', { confirmLabel: 'Pašalinti' }))) return;
    try {
      const result = await api<{ message: string }>(`/api/materials/${id}`, { method: 'DELETE' });
      flash.success(result.message, '/materials/mine');
      navigate('/materials/mine');
    } catch (e) {
      flash.error(errorMessage(e));
    }
  };

  const adminRemove = async () => {
    if (!(await confirm('Pašalinti medžiagą?', { confirmLabel: 'Pašalinti' }))) return;
    try {
      const result = await api<{ message: string }>(`/api/admin/materials/${id}`, { method: 'DELETE' });
      flash.success(result.message, '/materials');
      navigate('/materials');
    } catch (e) {
      flash.error(errorMessage(e));
    }
  };

  const fileUrl = `/api/materials/${m.id}/file`;
  const isImage = m.file?.mimeType.startsWith('image/');

  return (
    <Box sx={{ display: 'grid', gap: 3, gridTemplateColumns: { xs: '1fr', md: 'minmax(0, 2fr) minmax(280px, 1fr)' }, alignItems: 'start' }}>
      <Stack spacing={3} sx={{ minWidth: 0 }}>
        <Paper variant="outlined" sx={{ p: { xs: 2.5, md: 4 } }}>
          <Stack direction="row" spacing={1} sx={{ mb: 1.5, flexWrap: 'wrap' }}>
            <Chip size="small" color="primary" label={m.formLabel} />
            <Chip size="small" label={m.typeName} />
            <StatusChip status={m.status} label={m.statusLabel} testId="material-status" />
            {m.canAdminRemove && (
              <Button color="error" variant="outlined" size="small" startIcon={<DeleteOutlineRounded />} onClick={adminRemove}
                      data-testid="admin-delete-material" sx={{ ml: 'auto' }}>
                Pašalinti (administratorius)
              </Button>
            )}
          </Stack>
          <Typography variant="h1" data-testid="material-title" sx={{ wordBreak: 'break-word' }}>{m.title}</Typography>
          {m.path && (
            <Stack direction="row" spacing={1} sx={{ mt: 1, color: 'text.secondary', alignItems: 'center' }}>
              <SchoolRounded fontSize="small" />
              <Typography variant="body2">
                {`${m.path.universityName} › ${m.path.programName} › ${m.path.subjectName} › ${m.path.topicName}`}
              </Typography>
            </Stack>
          )}
          {m.description && <Typography sx={{ mt: 2, whiteSpace: 'pre-wrap' }}>{m.description}</Typography>}

          {m.file && (
            <Box sx={{ mt: 3 }}>
              <Divider sx={{ mb: 2 }} />
              <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} sx={{ alignItems: { sm: 'center' }, justifyContent: 'space-between' }}>
                <Box>
                  <Typography sx={{ fontWeight: 600 }}>{m.file.name}</Typography>
                  <Typography variant="body2" color="text.secondary">{fmtSize(m.file.size)}</Typography>
                </Box>
                {m.file.clean && (
                  <Button variant="contained" href={fileUrl} startIcon={<DownloadRounded />} data-testid="download">Atsisiųsti</Button>
                )}
              </Stack>
              {!m.file.clean && <Alert severity="warning" sx={{ mt: 2 }}>Failas laukia antivirusinės patikros.</Alert>}
              {m.file.clean && m.file.previewable && (
                isImage
                  ? <Box component="img" src={`${fileUrl}?inline=true`} alt="Peržiūra" sx={{ mt: 2, width: '100%', borderRadius: 2, border: 1, borderColor: 'divider' }} />
                  : <Box component="iframe" src={`${fileUrl}?inline=true`} title="Peržiūra" sx={{ mt: 2, width: '100%', height: '75vh', border: 1, borderColor: 'divider', borderRadius: 2 }} />
              )}
              {m.file.clean && !m.file.previewable && (
                <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>Šio formato peržiūra naršyklėje negalima – atsisiųskite failą.</Typography>
              )}
            </Box>
          )}

          {m.content && (
            <Box sx={{ mt: 3 }}>
              <Divider sx={{ mb: 2 }} />
              <Box className="markdown" data-testid="material-content" dangerouslySetInnerHTML={{ __html: m.content.html }} />
              {m.content.actionUrl && (
                <Button component={RouterLink} to={m.content.actionUrl} variant="contained" sx={{ mt: 2 }} data-testid="content-action">
                  {m.content.actionLabel}
                </Button>
              )}
            </Box>
          )}
        </Paper>

        {m.status === 'PUBLISHED' && (
          <Paper variant="outlined" sx={{ p: { xs: 2.5, md: 3 } }} id="comments">
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
              <ForumRounded color="primary" />
              <Typography variant="h4">Komentarai ({m.comments.length})</Typography>
            </Stack>
            <Stack spacing={2} divider={<Divider flexItem />}>
              {m.comments.map((c) => <Comment key={c.id} c={c} materialId={m.id} onChange={run} />)}
            </Stack>
            <Stack component="form" onSubmit={addComment} spacing={1.5} sx={{ mt: 3 }}>
              <TextField multiline minRows={2} placeholder="Jūsų komentaras" value={comment} onChange={(e) => setComment(e.target.value)}
                         slotProps={{ htmlInput: tid('comment-body', { maxLength: 2000 }) }} />
              <Box><Button type="submit" variant="contained" data-testid="comment-submit">Komentuoti</Button></Box>
            </Stack>
          </Paper>
        )}
      </Stack>

      <Stack spacing={3}>
        <Card>
          <CardContent>
            <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', mb: 2 }}>
              <Avatar sx={{ bgcolor: 'primary.main' }}>{m.authorName.charAt(0)}</Avatar>
              <Box>
                <Typography variant="body2" color="text.secondary">Autorius</Typography>
                <Typography sx={{ fontWeight: 600 }} data-testid="material-author">{m.authorName}</Typography>
              </Box>
            </Stack>
            <Stack spacing={0.5} sx={{ color: 'text.secondary' }}>
              {m.publishedAt && <Typography variant="body2">Paskelbta {fmt.dt(m.publishedAt)}</Typography>}
              <Typography variant="body2">Atsisiuntimų: {m.downloadCount}</Typography>
            </Stack>
            <Divider sx={{ my: 2 }} />
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
              <Typography variant="h2" component="span" data-testid="rating-avg">{fmtRating(m.ratingAvg)}</Typography>
              <Box>
                <Rating value={m.ratingAvg} precision={0.1} readOnly emptyIcon={<StarRounded fontSize="inherit" />} />
                <Typography variant="body2" color="text.secondary">
                  <span data-testid="rating-count">{m.ratingCount}</span> įvertinimų
                </Typography>
              </Box>
            </Stack>
            {m.status === 'PUBLISHED' && !m.mine && (
              <Stack component="form" onSubmit={rate} direction="row" spacing={1} sx={{ mt: 2 }}>
                <SelectField name="score" label="Jūsų įvertinimas" testId="rating-score" defaultValue={String(m.myScore ?? 5)} key={m.myScore ?? 'none'}>
                  {[5, 4, 3, 2, 1].map((s) => <option key={s} value={s}>{s} ★</option>)}
                </SelectField>
                <Button type="submit" variant="contained" sx={{ flexShrink: 0 }} data-testid="rating-submit">
                  {m.myScore == null ? 'Įvertinti' : 'Pakeisti'}
                </Button>
              </Stack>
            )}
            {m.mine && <Typography variant="body2" color="text.secondary" sx={{ mt: 2 }}>Savo medžiagos vertinti negalima.</Typography>}
          </CardContent>
        </Card>

        {m.mine && (
          <Card>
            <CardContent>
              <Stack spacing={1}>
                {m.form === 'FILE' && <Button component={RouterLink} to={`/materials/${m.id}/edit`} variant="outlined" startIcon={<EditRounded />} data-testid="edit-material">Redaguoti informaciją</Button>}
                {m.form === 'NOTE' && <Button component={RouterLink} to={`/notes/${m.id}`} variant="outlined" startIcon={<EditRounded />}>Atidaryti redaktoriuje</Button>}
                {m.form === 'FLASHCARDS' && <Button component={RouterLink} to={`/flashcards/${m.id}`} variant="outlined" startIcon={<EditRounded />}>Redaguoti korteles</Button>}
                {m.status !== 'REMOVED' && <Button color="error" startIcon={<DeleteOutlineRounded />} onClick={remove} data-testid="delete-material">Pašalinti</Button>}
              </Stack>
            </CardContent>
          </Card>
        )}
        {!m.mine && m.status === 'PUBLISHED' && (
          <Box><ReportButton targetType="MATERIAL" targetId={m.id} /></Box>
        )}
      </Stack>
    </Box>
  );
}

function Comment({ c, materialId, onChange }: {
  c: CommentRow; materialId: string; onChange: (action: () => Promise<{ message: string }>, after?: () => void) => Promise<void>;
}) {
  const { me } = useAuth();
  const fmt = useFmt();
  const confirm = useConfirm();
  const [editing, setEditing] = useState(false);
  const [body, setBody] = useState(c.body);
  void materialId;

  const remove = async () => {
    if (await confirm('Pašalinti komentarą?', { confirmLabel: 'Pašalinti' })) {
      onChange(() => api(`/api/comments/${c.id}`, { method: 'DELETE' }));
    }
  };

  return (
    <Box data-testid="comment">
      <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
        <Avatar sx={{ width: 30, height: 30, fontSize: 14 }}>{c.authorName.charAt(0)}</Avatar>
        <Typography sx={{ fontWeight: 600 }}>{c.authorName}</Typography>
        <Typography variant="body2" color="text.secondary">{fmt.dt(c.createdAt)}{c.edited && ' (redaguota)'}</Typography>
      </Stack>
      {editing ? (
        <Stack spacing={1} sx={{ mt: 1, pl: 5.5 }}>
          <TextField multiline minRows={2} value={body} onChange={(e) => setBody(e.target.value)} />
          <Stack direction="row" spacing={1}>
            <Button size="small" variant="contained"
                    onClick={() => onChange(() => api(`/api/comments/${c.id}`, { method: 'PUT', body: { body } }), () => setEditing(false))}>
              Išsaugoti</Button>
            <Button size="small" onClick={() => setEditing(false)}>Atšaukti</Button>
          </Stack>
        </Stack>
      ) : (
        <Typography sx={{ mt: 0.5, pl: 5.5, whiteSpace: 'pre-wrap' }}>{c.body}</Typography>
      )}
      <Stack direction="row" spacing={1} sx={{ pl: 4.5, mt: 0.5 }}>
        {c.mine && !editing && <Button size="small" onClick={() => setEditing(true)}>Redaguoti</Button>}
        {(c.mine || me?.admin) && <Button size="small" color="error" onClick={remove} data-testid="comment-delete">Pašalinti</Button>}
        {!c.mine && <ReportButton targetType="COMMENT" targetId={c.id} testId="comment-report" small />}
      </Stack>
    </Box>
  );
}
