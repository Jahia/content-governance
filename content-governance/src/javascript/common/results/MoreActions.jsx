import React, {useEffect, useRef, useState} from 'react';
import PropTypes from 'prop-types';
import {Button, MoreVert} from '@jahia/moonstone';
import {useGovernanceTranslation} from '../i18n';
import styles from './Results.module.css';

/** Whether a list holds an action that shows: an action of another module may render nothing. */
const hasAction = list => Boolean(list?.querySelector('button, a[href]'));

/**
 * The ⋯ button of a result card, and the actions it opens below it. A click outside or Escape closes
 * it, and so does a click on one of its actions. The actions stay mounted while the list is closed, and
 * the button shows only while one of them shows: an action of another module decides on its own
 * whether it shows, such as Fix with the assistant for a user who may not use the chat.
 */
export const MoreActions = ({children}) => {
    const {t} = useGovernanceTranslation('common');
    const [open, setOpen] = useState(false);
    const [filled, setFilled] = useState(false);
    const root = useRef(null);
    const list = useRef(null);

    useEffect(() => {
        const node = list.current;
        if (!node) {
            return undefined;
        }
        const update = () => setFilled(hasAction(node));
        update();
        const observer = new MutationObserver(update);
        observer.observe(node, {childList: true, subtree: true});
        return () => observer.disconnect();
    }, []);

    useEffect(() => {
        if (!open) {
            return undefined;
        }
        const onPointer = event => {
            if (root.current && !root.current.contains(event.target)) {
                setOpen(false);
            }
        };
        const onKey = event => {
            if (event.key === 'Escape') {
                setOpen(false);
            }
        };
        document.addEventListener('mousedown', onPointer);
        document.addEventListener('keydown', onKey);
        return () => {
            document.removeEventListener('mousedown', onPointer);
            document.removeEventListener('keydown', onKey);
        };
    }, [open]);

    return (
        <span ref={root} className={styles.more}>
            {filled && (
                <Button size="small"
                        variant="ghost"
                        icon={<MoreVert/>}
                        aria-label={t('results.moreActions')}
                        aria-expanded={open}
                        onClick={() => setOpen(value => !value)}/>
            )}
            {/* A click on an action inside closes the list once the action ran */}
            {/* eslint-disable-next-line jsx-a11y/click-events-have-key-events, jsx-a11y/no-static-element-interactions */}
            <span ref={list} className={styles.moreList} hidden={!(open && filled)} onClick={() => setOpen(false)}>
                {children}
            </span>
        </span>
    );
};

MoreActions.propTypes = {
    // The actions, as buttons
    children: PropTypes.node.isRequired
};
