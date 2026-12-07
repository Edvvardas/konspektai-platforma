import type { FormEvent } from 'react';
import { Link as RouterLink, useNavigate, useParams } from 'react-router-dom';
import {
  Avatar, Box, Button, Card, CardContent, Checkbox, Chip, FormControlLabel, List, ListItem, ListItemAvatar,
  ListItemText, Stack, TextField, Typography,
} from '@mui/material';
import EditNoteRounded from '@mui/icons-material/EditNoteRounded';
import PersonAddRounded from '@mui/icons-material/PersonAddRounded';
import PublishRounded from '@mui/icons-material/PublishRounded';
import { api, formJson } from '../../api';
import { PageLoader } from '../../auth';
import { useConfirm } from '../../confirm';
import { useFlash } from '../../flash';
import { tid } from '../../format';
import { errorMessage, useApi } from '../../useApi';
import type { CatalogTree, NoteEditor as NoteEditorData } from '../../types';
import CatalogSelects from '../../components/CatalogSelects';
import ErrorView from '../../components/ErrorView';
import PageHeader from '../../components/PageHeader';
import StatusChip from '../../components/StatusChip';
import CollabArea from './CollabArea';

export default function NoteEditor() {
  const { id } = useParams();
  const { data, error, reload } = useApi<NoteEditorData>(`/api/notes/${id}`);
  const { data: tree } = useApi<CatalogTree>('/api/catalog/tree');
  const flash = useFlash();
  const confirm = useConfirm();
  const navigate = useNavigate();
  if (error) return <ErrorView error={error} />;
  if (!data || !tree) return <PageLoader />;
  const { note, path } = data;
  const m = note.material;

  const act = async (action: () => Promise<{ message: string }>, after?: (message: string) => void) => {
    try {
      const result = await action();
      if (after) after(result.message);
      else {
        flash.success(result.message);
        await reload();
      }
    } catch (e) {
      flash.error(errorMessage(e));
    }
  };

  const invite = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const form = e.currentTarget;
    act(() => api(`/api/notes/${id}/invite`, { body: { email: new FormData(form).get('email') } })).then(() => form.reset());
  };

  const revoke = async (userId: string) => {
    if (await confirm('Atšaukti šio bendraautorio redagavimo teisę?', { confirmLabel: 'Atšaukti teisę' })) {
      act(() => api(`/api/notes/${id}/coauthors/${userId}`, { method: 'DELETE' }));
    }
  };

  const publish = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const body = formJson(e.currentTarget, ['rightsConfirmed']);
    act(() => api(`/api/notes/${id}/publish`, { body }), (message) => {
      flash.success(message, `/materials/${id}`);
      navigate(`/materials/${id}`);
    });
  };

  const remove = async () => {
    if (await confirm('Ar tikrai ištrinti šį konspektą?', { confirmLabel: 'Ištrinti' })) {
      act(() => api(`/api/notes/${id}`, { method: 'DELETE' }), (message) => {
        flash.success(message, '/notes');
        navigate('/notes');
      });
    }
  };

  return (
    <>
      <PageHeader title={m.title} testId="note-heading" icon={<EditNoteRounded />}
                  subtitle={`Autorius: ${note.authorName}`}
                  chip={<StatusChip status={m.status} label={data.statusLabel} />} />
      <Box sx={{ display: 'grid', gap: 3, gridTemplateColumns: { xs: '1fr', md: 'minmax(0, 2.3fr) minmax(280px, 1fr)' }, alignItems: 'start' }}>
        <CollabArea noteId={m.id} initial={note.content} title={m.title} editable={note.editable} />

        <Stack spacing={3}>
          <Card>
            <CardContent>
              <Typography variant="h5" sx={{ mb: 1 }}>Bendraautoriai</Typography>
              <List dense disablePadding>
                {note.coauthors.map((c) => (
                  <ListItem key={c.userId} data-testid="coauthor" disableGutters
                            secondaryAction={note.author && c.active
                              ? <Button size="small" color="error" onClick={() => revoke(c.userId)} data-testid="revoke">Atšaukti</Button>
                              : undefined}>
                    <ListItemAvatar><Avatar sx={{ width: 32, height: 32 }}>{c.name.charAt(0)}</Avatar></ListItemAvatar>
                    <ListItemText primary={<>{c.name} {!c.active && <Chip size="small" label="atšaukta" sx={{ ml: 0.5 }} />}</>}
                                  secondary={c.email} />
                  </ListItem>
                ))}
                {note.coauthors.length === 0 && <Typography variant="body2" color="text.secondary">Bendraautorių nėra.</Typography>}
              </List>
              {note.author && (
                <Stack component="form" onSubmit={invite} spacing={1.5} sx={{ mt: 2 }}>
                  <TextField name="email" type="email" label="Pakviesti pagal el. paštą" required slotProps={{ htmlInput: tid('invite-email') }} />
                  <Button type="submit" variant="outlined" startIcon={<PersonAddRounded />} data-testid="invite-submit">Pakviesti</Button>
                </Stack>
              )}
            </CardContent>
          </Card>

          {note.author && m.status === 'DRAFT' && (
            <Card>
              <CardContent>
                <Typography variant="h5" sx={{ mb: 2 }}>Paskelbti</Typography>
                <Stack component="form" onSubmit={publish} spacing={2}>
                  <TextField name="title" label="Pavadinimas" defaultValue={m.title} slotProps={{ htmlInput: tid('publish-title', { maxLength: 200 }) }} />
                  <TextField name="description" label="Aprašymas" multiline minRows={2} defaultValue={m.description ?? ''} />
                  <CatalogSelects tree={tree} emptyLabel="— pasirinkite —" columns={1} initial={{
                    universityId: path?.universityId, programId: path?.programId, subjectId: path?.subjectId, topicId: m.topicId, typeId: m.typeId,
                  }} />
                  <FormControlLabel label="Patvirtinu, kad turiu teisę dalintis šiuo turiniu."
                                    control={<Checkbox name="rightsConfirmed" value="true" slotProps={{ input: tid('publish-rights') }} />} />
                  <Button type="submit" variant="contained" startIcon={<PublishRounded />} data-testid="publish-submit">Paskelbti konspektą</Button>
                </Stack>
              </CardContent>
            </Card>
          )}
          {m.status === 'PUBLISHED' && (
            <Card>
              <CardContent>
                <Typography sx={{ mb: 1.5 }}>Konspektas paskelbtas – pakeitimai matomi iš karto.</Typography>
                <Button component={RouterLink} to={`/materials/${m.id}`} variant="outlined">Peržiūrėti viešą puslapį</Button>
              </CardContent>
            </Card>
          )}
          {note.author && <Box><Button color="error" onClick={remove}>Ištrinti konspektą</Button></Box>}
        </Stack>
      </Box>
    </>
  );
}
